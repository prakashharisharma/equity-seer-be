package com.equityseer.service.strategy.mtf;

import com.equityseer.type.MonthlyEntryStrategy;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component("mtfBacktestPerformanceAnalyzer")
public class BacktestPerformanceAnalyzer {

  public PerformanceMetrics analyze(
      double initialEquity,
      List<EquityPoint> curve,
      List<ClosedTrade> trades,
      double benchmarkStart,
      double benchmarkEnd) {
    double finalEquity = curve.isEmpty() ? initialEquity : curve.get(curve.size() - 1).getEquity();
    double years = years(curve);
    List<ClosedTrade> wins = trades.stream().filter(t -> t.getPnl() > 0).toList();
    List<ClosedTrade> losses = trades.stream().filter(t -> t.getPnl() <= 0).toList();
    double grossProfit = wins.stream().mapToDouble(ClosedTrade::getPnl).sum();
    double grossLoss = Math.abs(losses.stream().mapToDouble(ClosedTrade::getPnl).sum());
    double avgWin = averagePnl(wins);
    double avgLoss = averagePnl(losses);
    double winRate = trades.isEmpty() ? 0.0 : (double) wins.size() / trades.size();
    return PerformanceMetrics.builder()
        .cagr(cagr(initialEquity, finalEquity, years))
        .totalReturn(totalReturn(initialEquity, finalEquity))
        .maxDrawdown(maxDrawdown(curve))
        .winRate(winRate)
        .profitFactor(
            grossLoss == 0
                ? (grossProfit > 0 ? Double.POSITIVE_INFINITY : 0.0)
                : grossProfit / grossLoss)
        .averageWinningTrade(avgWin)
        .averageLosingTrade(avgLoss)
        .expectancy(winRate * avgWin + (1 - winRate) * avgLoss)
        .sharpeRatio(sharpe(curve))
        .averageHoldingPeriodMonths(averageHolding(trades))
        .totalTrades(trades.size())
        .averagePortfolioExposure(averageExposure(curve))
        .strategyPnl(strategyPnl(trades))
        .benchmarkTotalReturn(totalReturn(benchmarkStart, benchmarkEnd))
        .benchmarkCagr(cagr(benchmarkStart, benchmarkEnd, years))
        .build();
  }

  static double totalReturn(double start, double end) {
    if (start <= 0) {
      return 0.0;
    }
    return (end / start) - 1.0;
  }

  static double cagr(double start, double end, double years) {
    if (start <= 0 || years <= 0) {
      return 0.0;
    }
    return Math.pow(end / start, 1.0 / years) - 1.0;
  }

  static double maxDrawdown(List<EquityPoint> curve) {
    double peak = 0.0;
    double maxDd = 0.0;
    for (EquityPoint point : curve) {
      peak = Math.max(peak, point.getEquity());
      if (peak > 0) {
        maxDd = Math.max(maxDd, (peak - point.getEquity()) / peak);
      }
    }
    return maxDd;
  }

  static double sharpe(List<EquityPoint> curve) {
    List<Double> returns = monthlyReturns(curve);
    if (returns.size() < 2) {
      return 0.0;
    }
    double mean = returns.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
    double variance =
        returns.stream().mapToDouble(r -> (r - mean) * (r - mean)).sum() / (returns.size() - 1);
    double std = Math.sqrt(variance);
    if (std == 0) {
      return 0.0;
    }
    return (mean / std) * Math.sqrt(12.0);
  }

  private static List<Double> monthlyReturns(List<EquityPoint> curve) {
    List<Double> returns = new ArrayList<>();
    for (int i = 1; i < curve.size(); i++) {
      double prev = curve.get(i - 1).getEquity();
      if (prev > 0) {
        returns.add(curve.get(i).getEquity() / prev - 1.0);
      }
    }
    return returns;
  }

  private static double years(List<EquityPoint> curve) {
    if (curve.size() < 2) {
      return 0.0;
    }
    LocalDate start = curve.get(0).getDate();
    LocalDate end = curve.get(curve.size() - 1).getDate();
    return ChronoUnit.DAYS.between(start, end) / 365.25;
  }

  private static double averagePnl(List<ClosedTrade> trades) {
    if (trades.isEmpty()) {
      return 0.0;
    }
    return trades.stream().mapToDouble(ClosedTrade::getPnl).average().orElse(0.0);
  }

  private static double averageHolding(List<ClosedTrade> trades) {
    if (trades.isEmpty()) {
      return 0.0;
    }
    return trades.stream().mapToInt(ClosedTrade::getHoldingMonths).average().orElse(0.0);
  }

  private static double averageExposure(List<EquityPoint> curve) {
    if (curve.isEmpty()) {
      return 0.0;
    }
    return curve.stream()
        .mapToDouble(p -> p.getEquity() == 0 ? 0.0 : p.getInvested() / p.getEquity())
        .average()
        .orElse(0.0);
  }

  private static Map<String, Double> strategyPnl(List<ClosedTrade> trades) {
    Map<MonthlyEntryStrategy, Double> pnl = new EnumMap<>(MonthlyEntryStrategy.class);
    for (MonthlyEntryStrategy strategy : MonthlyEntryStrategy.values()) {
      pnl.put(strategy, 0.0);
    }
    for (ClosedTrade trade : trades) {
      if (trade.getStrategies() == null) {
        continue;
      }
      for (MonthlyEntryStrategy strategy : trade.getStrategies()) {
        pnl.merge(strategy, trade.getPnl(), Double::sum);
      }
    }
    return Map.of(
        MonthlyEntryStrategy.EMA_BULLISH_CROSSOVER.name(),
        pnl.get(MonthlyEntryStrategy.EMA_BULLISH_CROSSOVER),
        MonthlyEntryStrategy.BULLISH_REVERSAL.name(),
        pnl.get(MonthlyEntryStrategy.BULLISH_REVERSAL),
        MonthlyEntryStrategy.BULLISH_CONTINUATION.name(),
        pnl.get(MonthlyEntryStrategy.BULLISH_CONTINUATION));
  }
}
