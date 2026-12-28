package com.equityseer.service.engine.backtest;

import com.equityseer.config.engine.BacktestConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.ClosedTrade;
import com.equityseer.modal.engine.EquityPoint;
import com.equityseer.modal.engine.PerformanceMetrics;
import com.equityseer.modal.engine.SimulationResult;
import com.equityseer.modal.engine.StrategyStats;
import com.equityseer.service.engine.series.PointInTimeSeries;
import com.equityseer.type.engine.EntryStrategy;
import com.equityseer.type.engine.ResultClass;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** Portfolio, trade and benchmark metrics of a simulation, and its A/B/C classification. */
@Service
public class PerformanceAnalyzer {

  static final double SESSIONS_PER_YEAR = 252.0;
  private static final double DAYS_PER_YEAR = 365.25;
  private static final double PCT = 100.0;

  public PerformanceMetrics analyze(
      SimulationResult result, PointInTimeSeries benchmark, BacktestConfig config) {
    List<EquityPoint> curve = result.equityCurve();
    double initial = result.initialCapital().doubleValue();
    double[] equity = curve.stream().mapToDouble(point -> point.equity().doubleValue()).toArray();
    LocalDate start = curve.isEmpty() ? result.startDate() : curve.getFirst().date();
    LocalDate end = curve.isEmpty() ? result.endDate() : curve.getLast().date();
    double cagr = cagrPct(initial, result.finalEquity().doubleValue(), start, end);
    Drawdown drawdown = drawdown(curve, initial);
    double[] returns = dailyReturns(initial, equity);
    double riskFreeDaily = config.getRiskFreeRatePct() / PCT / SESSIONS_PER_YEAR;
    TradeSummary trades = TradeSummary.of(result.trades());
    double[] benchmarkCloses = benchmarkCloses(benchmark, start, end);
    double benchmarkCagr =
        benchmarkCloses.length < 2
            ? 0.0
            : cagrPct(benchmarkCloses[0], benchmarkCloses[benchmarkCloses.length - 1], start, end);
    Classification classification =
        classify(cagr, drawdown.maxPct(), trades.profitFactor(), benchmarkCagr, config);
    return new PerformanceMetrics(
        start,
        end,
        result.initialCapital(),
        result.finalEquity(),
        (result.finalEquity().doubleValue() / initial - 1.0) * PCT,
        cagr,
        drawdown.maxPct(),
        drawdown.maxDays(),
        stdDev(returns) * Math.sqrt(SESSIONS_PER_YEAR) * PCT,
        sharpe(returns, riskFreeDaily),
        sortino(returns, riskFreeDaily),
        drawdown.maxPct() > 0 ? cagr / drawdown.maxPct() : 0.0,
        trades.count(),
        trades.winRatePct(),
        trades.averageWinR(),
        trades.averageLossR(),
        trades.expectancyR(),
        trades.profitFactor(),
        trades.payoffRatio(),
        trades.averageHoldingDays(),
        trades.maxConsecutiveLosses(),
        exposurePct(curve),
        result.totalCosts(),
        benchmarkCagr,
        closeDrawdownPct(benchmarkCloses),
        yearlyReturnsPct(curve, initial),
        byStrategy(result.trades()),
        classification.result(),
        classification.reasons());
  }

  static double cagrPct(double initial, double last, LocalDate start, LocalDate end) {
    double years = ChronoUnit.DAYS.between(start, end) / DAYS_PER_YEAR;
    if (initial <= 0 || last <= 0 || years <= 0) {
      return 0.0;
    }
    return (Math.pow(last / initial, 1.0 / years) - 1.0) * PCT;
  }

  record Drawdown(double maxPct, long maxDays) {}

  /**
   * Deepest peak-to-trough fall of equity, and the longest time below a previous peak (to recovery,
   * or to the last point when never recovered). The initial capital counts as the first peak.
   */
  static Drawdown drawdown(List<EquityPoint> curve, double initial) {
    double peak = initial;
    LocalDate peakDate = curve.isEmpty() ? null : curve.getFirst().date();
    double maxPct = 0.0;
    long maxDays = 0;
    for (EquityPoint point : curve) {
      double value = point.equity().doubleValue();
      if (value >= peak) {
        peak = value;
        peakDate = point.date();
      } else {
        maxPct = Math.max(maxPct, (peak - value) / peak * PCT);
        maxDays = Math.max(maxDays, ChronoUnit.DAYS.between(peakDate, point.date()));
      }
    }
    return new Drawdown(maxPct, maxDays);
  }

  static double closeDrawdownPct(double[] closes) {
    double peak = 0.0;
    double maxPct = 0.0;
    for (double close : closes) {
      peak = Math.max(peak, close);
      if (peak > 0) {
        maxPct = Math.max(maxPct, (peak - close) / peak * PCT);
      }
    }
    return maxPct;
  }

  static double[] dailyReturns(double initial, double[] equity) {
    double[] returns = new double[equity.length];
    double previous = initial;
    for (int i = 0; i < equity.length; i++) {
      returns[i] = previous > 0 ? equity[i] / previous - 1.0 : 0.0;
      previous = equity[i];
    }
    return returns;
  }

  static double sharpe(double[] returns, double riskFreeDaily) {
    double deviation = stdDev(returns);
    return deviation > 0
        ? (mean(returns) - riskFreeDaily) / deviation * Math.sqrt(SESSIONS_PER_YEAR)
        : 0.0;
  }

  /** Downside deviation measured below the risk-free rate over all sessions. */
  static double sortino(double[] returns, double riskFreeDaily) {
    if (returns.length == 0) {
      return 0.0;
    }
    double sumSquares = 0.0;
    for (double value : returns) {
      double shortfall = Math.min(0.0, value - riskFreeDaily);
      sumSquares += shortfall * shortfall;
    }
    double downside = Math.sqrt(sumSquares / returns.length);
    return downside > 0
        ? (mean(returns) - riskFreeDaily) / downside * Math.sqrt(SESSIONS_PER_YEAR)
        : 0.0;
  }

  static double mean(double[] values) {
    double sum = 0.0;
    for (double value : values) {
      sum += value;
    }
    return values.length == 0 ? 0.0 : sum / values.length;
  }

  static double stdDev(double[] values) {
    if (values.length < 2) {
      return 0.0;
    }
    double average = mean(values);
    double sum = 0.0;
    for (double value : values) {
      sum += (value - average) * (value - average);
    }
    return Math.sqrt(sum / (values.length - 1));
  }

  private static double exposurePct(List<EquityPoint> curve) {
    return curve.stream()
            .filter(point -> point.equity().signum() > 0)
            .mapToDouble(point -> point.invested().doubleValue() / point.equity().doubleValue())
            .average()
            .orElse(0.0)
        * PCT;
  }

  /** Calendar-year returns; partial first and last years are measured over the covered dates. */
  static Map<Integer, Double> yearlyReturnsPct(List<EquityPoint> curve, double initial) {
    Map<Integer, Double> lastByYear = new TreeMap<>();
    for (EquityPoint point : curve) {
      lastByYear.put(point.date().getYear(), point.equity().doubleValue());
    }
    Map<Integer, Double> returns = new TreeMap<>();
    double previous = initial;
    for (Map.Entry<Integer, Double> entry : lastByYear.entrySet()) {
      returns.put(entry.getKey(), (entry.getValue() / previous - 1.0) * PCT);
      previous = entry.getValue();
    }
    return returns;
  }

  private static double[] benchmarkCloses(
      PointInTimeSeries benchmark, LocalDate start, LocalDate end) {
    if (benchmark == null) {
      return new double[0];
    }
    return benchmark.dailyChronological().stream()
        .filter(candle -> !candle.getDate().isBefore(start) && !candle.getDate().isAfter(end))
        .map(StockOHLCV::getClose)
        .mapToDouble(BigDecimal::doubleValue)
        .toArray();
  }

  static Map<EntryStrategy, StrategyStats> byStrategy(List<ClosedTrade> trades) {
    Map<EntryStrategy, StrategyStats> stats = new EnumMap<>(EntryStrategy.class);
    trades.stream()
        .collect(Collectors.groupingBy(ClosedTrade::strategy))
        .forEach((strategy, list) -> stats.put(strategy, TradeSummary.of(list).stats()));
    return stats;
  }

  record Classification(ResultClass result, List<String> reasons) {}

  /**
   * A when every target is met; B when profit factor reaches the B floor and CAGR beats the
   * benchmark's buy-and-hold; C otherwise.
   */
  static Classification classify(
      double cagrPct,
      double maxDrawdownPct,
      double profitFactor,
      double benchmarkCagrPct,
      BacktestConfig config) {
    boolean cagrMet = cagrPct >= config.getTargetCagrPct();
    boolean drawdownMet = maxDrawdownPct <= config.getTargetMaxDrawdownPct();
    boolean profitFactorMet = profitFactor >= config.getTargetProfitFactor();
    List<String> reasons = new ArrayList<>();
    reasons.add(target("CAGR", cagrPct, ">=", config.getTargetCagrPct(), cagrMet));
    reasons.add(
        target(
            "Max drawdown", maxDrawdownPct, "<=", config.getTargetMaxDrawdownPct(), drawdownMet));
    reasons.add(
        target(
            "Profit factor", profitFactor, ">=", config.getTargetProfitFactor(), profitFactorMet));
    if (cagrMet && drawdownMet && profitFactorMet) {
      return new Classification(ResultClass.A, reasons);
    }
    boolean beatsBenchmark = cagrPct > benchmarkCagrPct;
    reasons.add(
        String.format(
            "CAGR %.2f %s benchmark %.2f", cagrPct, beatsBenchmark ? ">" : "<=", benchmarkCagrPct));
    if (profitFactor >= config.getMinProfitFactorForB() && beatsBenchmark) {
      return new Classification(ResultClass.B, reasons);
    }
    return new Classification(ResultClass.C, reasons);
  }

  private static String target(
      String name, double value, String comparison, double target, boolean met) {
    return String.format(
        "%s %.2f (target %s %.2f): %s", name, value, comparison, target, met ? "met" : "missed");
  }

  /** Trade-level statistics. */
  record TradeSummary(
      int count,
      double winRatePct,
      double averageWinR,
      double averageLossR,
      double expectancyR,
      double profitFactor,
      double payoffRatio,
      double averageHoldingDays,
      int maxConsecutiveLosses,
      BigDecimal netPnl) {

    static TradeSummary of(List<ClosedTrade> trades) {
      List<ClosedTrade> ordered =
          trades.stream().sorted(Comparator.comparing(ClosedTrade::exitDate)).toList();
      double wins = ordered.stream().filter(ClosedTrade::winner).count();
      double averageWinR = averageR(ordered, true);
      double averageLossR = averageR(ordered, false);
      return new TradeSummary(
          ordered.size(),
          ordered.isEmpty() ? 0.0 : wins / ordered.size() * PCT,
          averageWinR,
          averageLossR,
          ordered.stream().mapToDouble(ClosedTrade::rMultiple).average().orElse(0.0),
          profitFactor(ordered),
          averageLossR < 0 ? averageWinR / -averageLossR : 0.0,
          ordered.stream().mapToLong(ClosedTrade::holdingDays).average().orElse(0.0),
          maxConsecutiveLosses(ordered),
          ordered.stream().map(ClosedTrade::netPnl).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    StrategyStats stats() {
      return new StrategyStats(
          count, winRatePct, profitFactor, expectancyR, averageHoldingDays, netPnl);
    }

    private static double averageR(List<ClosedTrade> trades, boolean winners) {
      return trades.stream()
          .filter(trade -> trade.winner() == winners)
          .mapToDouble(ClosedTrade::rMultiple)
          .average()
          .orElse(0.0);
    }

    static double profitFactor(List<ClosedTrade> trades) {
      double gains = 0.0;
      double losses = 0.0;
      for (ClosedTrade trade : trades) {
        double pnl = trade.netPnl().doubleValue();
        if (pnl > 0) {
          gains += pnl;
        } else {
          losses -= pnl;
        }
      }
      if (losses == 0.0) {
        return gains > 0 ? Double.POSITIVE_INFINITY : 0.0;
      }
      return gains / losses;
    }

    private static int maxConsecutiveLosses(List<ClosedTrade> ordered) {
      int longest = 0;
      int current = 0;
      for (ClosedTrade trade : ordered) {
        current = trade.winner() ? 0 : current + 1;
        longest = Math.max(longest, current);
      }
      return longest;
    }
  }
}
