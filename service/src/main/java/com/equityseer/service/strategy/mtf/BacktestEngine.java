package com.equityseer.service.strategy.mtf;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.type.TimeFrame;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service("mtfBacktestEngine")
@RequiredArgsConstructor
public class BacktestEngine {

  private final StockOHLCVService stockOHLCVService;
  private final MultiTimeframeTradingStrategy tradingStrategy;
  private final MonthlyExitAnalyzer monthlyExitAnalyzer;
  private final TimeframeSnapshotFactory snapshotFactory;
  private final RiskManagementService riskManagementService;
  private final BacktestPerformanceAnalyzer performanceAnalyzer;

  public BacktestResult run(BacktestRequest request) {
    MultiTimeframeStrategyConfig config = request.getConfig();
    PortfolioPositionManager portfolio = new PortfolioPositionManager(config.getInitialEquity());
    List<EquityPoint> curve = new ArrayList<>();
    List<PendingEntry> pending = new ArrayList<>();
    List<YearMonth> months = monthEnds(request.getFrom(), request.getTo());
    for (YearMonth month : months) {
      LocalDate monthEnd = month.atEndOfMonth();
      fillEntries(pending, monthEnd, request, portfolio);
      pending.clear();
      processExits(monthEnd, request, portfolio);
      pending.addAll(collectSignals(monthEnd, request, portfolio));
      curve.add(equityPoint(monthEnd, request.getSymbols(), portfolio, config));
    }
    closeRemaining(months, request, portfolio);
    return toResult(request, portfolio, curve);
  }

  public List<BacktestResult> runWalkForward(
      BacktestRequest template, int inSampleMonths, int outSampleMonths) {
    List<BacktestResult> folds = new ArrayList<>();
    YearMonth cursor = YearMonth.from(template.getFrom());
    YearMonth end = YearMonth.from(template.getTo());
    int fold = 1;
    while (!cursor.plusMonths(inSampleMonths + outSampleMonths - 1L).isAfter(end)) {
      LocalDate oosFrom = cursor.plusMonths(inSampleMonths).atDay(1);
      LocalDate oosTo = cursor.plusMonths(inSampleMonths + outSampleMonths - 1L).atEndOfMonth();
      BacktestRequest foldRequest =
          template.toBuilder()
              .experimentName(template.getExperimentName() + "-WF" + fold)
              .from(oosFrom)
              .to(oosTo)
              .build();
      folds.add(run(foldRequest));
      cursor = cursor.plusMonths(outSampleMonths);
      fold++;
    }
    return folds;
  }

  private void fillEntries(
      List<PendingEntry> pending,
      LocalDate monthEnd,
      BacktestRequest request,
      PortfolioPositionManager portfolio) {
    pending.sort(
        Comparator.comparing(PendingEntry::getRankSlope)
            .reversed()
            .thenComparing(Comparator.comparing(PendingEntry::getRankAdx).reversed()));
    for (PendingEntry entry : pending) {
      tryOpen(entry, monthEnd, request, portfolio);
    }
  }

  private void tryOpen(
      PendingEntry entry,
      LocalDate monthEnd,
      BacktestRequest request,
      PortfolioPositionManager portfolio) {
    if (portfolio.hasPosition(entry.getSymbol())) {
      return;
    }
    StockOHLCV bar = monthlyBar(entry.getSymbol(), monthEnd, request.getConfig());
    if (bar == null) {
      return;
    }
    openPosition(entry, bar, request, portfolio);
  }

  private void openPosition(
      PendingEntry entry,
      StockOHLCV bar,
      BacktestRequest request,
      PortfolioPositionManager portfolio) {
    MultiTimeframeStrategyConfig config = request.getConfig();
    double entryPrice = bar.getOpen().doubleValue();
    double stop = riskManagementService.initialStop(entryPrice, entry.getAtr(), config);
    Map<String, Double> marks = lastCloses(request.getSymbols(), bar.getDate(), config);
    double equity = portfolio.markToMarket(marks);
    long qty =
        riskManagementService.quantity(
            equity, entryPrice, stop, config, portfolio.getCash(), portfolio.openCount());
    if (qty <= 0) {
      return;
    }
    OpenPosition position = toPosition(entry, bar.getDate(), entryPrice, stop, qty);
    double costs = request.getCosts().roundTripCost(entryPrice * qty) / 2.0;
    portfolio.open(position, costs);
  }

  private void processExits(
      LocalDate monthEnd, BacktestRequest request, PortfolioPositionManager portfolio) {
    List<String> held = new ArrayList<>(portfolio.getOpenPositions().keySet());
    for (String symbol : held) {
      maybeExit(symbol, monthEnd, request, portfolio);
    }
  }

  private void maybeExit(
      String symbol,
      LocalDate monthEnd,
      BacktestRequest request,
      PortfolioPositionManager portfolio) {
    OpenPosition position = portfolio.getOpenPositions().get(symbol);
    TimeframeSnapshot snapshot =
        monthlySnapshot(symbol, monthEnd, request.getConfig()).orElse(null);
    StockOHLCV bar = monthlyBar(symbol, monthEnd, request.getConfig());
    if (position == null || snapshot == null || bar == null) {
      return;
    }
    monthlyExitAnalyzer.markHighestClose(position, snapshot.close());
    double open = bar.getOpen().doubleValue();
    double low = bar.getLow().doubleValue();
    if (!monthlyExitAnalyzer.shouldExit(snapshot, position, request.getConfig(), low, open)) {
      return;
    }
    double exitPrice =
        monthlyExitAnalyzer.resolveExitPrice(position, snapshot, request.getConfig(), open, low);
    double costs = request.getCosts().roundTripCost(exitPrice * position.getQuantity()) / 2.0;
    portfolio.close(symbol, exitPrice, costs, monthEnd);
  }

  private List<PendingEntry> collectSignals(
      LocalDate monthEnd, BacktestRequest request, PortfolioPositionManager portfolio) {
    List<PendingEntry> next = new ArrayList<>();
    for (String symbol : request.getSymbols()) {
      if (portfolio.hasPosition(symbol)) {
        continue;
      }
      StrategyEvaluation evaluation =
          tradingStrategy.evaluate(symbol, monthEnd, request.getConfig());
      if (evaluation.isBuy()) {
        next.add(toPending(evaluation));
      }
    }
    return next;
  }

  private void closeRemaining(
      List<YearMonth> months, BacktestRequest request, PortfolioPositionManager portfolio) {
    if (months.isEmpty()) {
      return;
    }
    LocalDate last = months.get(months.size() - 1).atEndOfMonth();
    List<String> held = new ArrayList<>(portfolio.getOpenPositions().keySet());
    for (String symbol : held) {
      StockOHLCV bar = monthlyBar(symbol, last, request.getConfig());
      if (bar == null) {
        continue;
      }
      OpenPosition position = portfolio.getOpenPositions().get(symbol);
      double costs =
          request.getCosts().roundTripCost(bar.getClose().doubleValue() * position.getQuantity())
              / 2.0;
      portfolio.close(symbol, bar.getClose().doubleValue(), costs, last);
    }
  }

  private BacktestResult toResult(
      BacktestRequest request, PortfolioPositionManager portfolio, List<EquityPoint> curve) {
    double initial = request.getConfig().getInitialEquity();
    double[] benchmark = benchmarkRange(request);
    PerformanceMetrics metrics =
        performanceAnalyzer.analyze(
            initial, curve, portfolio.getClosedTrades(), benchmark[0], benchmark[1]);
    double finalEquity = curve.isEmpty() ? initial : curve.get(curve.size() - 1).getEquity();
    return BacktestResult.builder()
        .experimentName(request.getExperimentName())
        .initialEquity(initial)
        .finalEquity(finalEquity)
        .trades(portfolio.getClosedTrades())
        .equityCurve(curve)
        .metrics(metrics)
        .build();
  }

  private EquityPoint equityPoint(
      LocalDate monthEnd,
      List<String> symbols,
      PortfolioPositionManager portfolio,
      MultiTimeframeStrategyConfig config) {
    Map<String, Double> marks = lastCloses(symbols, monthEnd, config);
    double equity = portfolio.markToMarket(marks);
    return EquityPoint.builder()
        .date(monthEnd)
        .equity(equity)
        .invested(portfolio.investedValue(marks))
        .cash(portfolio.getCash())
        .build();
  }

  private Map<String, Double> lastCloses(
      List<String> symbols, LocalDate monthEnd, MultiTimeframeStrategyConfig config) {
    Map<String, Double> marks = new HashMap<>();
    for (String symbol : symbols) {
      StockOHLCV bar = monthlyBar(symbol, monthEnd, config);
      if (bar != null) {
        marks.put(symbol, bar.getClose().doubleValue());
      }
    }
    return marks;
  }

  private java.util.Optional<TimeframeSnapshot> monthlySnapshot(
      String symbol, LocalDate monthEnd, MultiTimeframeStrategyConfig config) {
    List<StockOHLCV> data =
        stockOHLCVService.get(symbol, TimeFrame.MONTHLY, config.getMonthlyFetchCount(), monthEnd);
    return snapshotFactory.create(symbol, data, config);
  }

  private StockOHLCV monthlyBar(
      String symbol, LocalDate monthEnd, MultiTimeframeStrategyConfig config) {
    List<StockOHLCV> data =
        stockOHLCVService.get(symbol, TimeFrame.MONTHLY, config.getMonthlyFetchCount(), monthEnd);
    if (data == null || data.isEmpty()) {
      return null;
    }
    return data.get(0);
  }

  private double[] benchmarkRange(BacktestRequest request) {
    String symbol =
        request.getBenchmarkSymbol() != null
            ? request.getBenchmarkSymbol()
            : request.getConfig().getBenchmarkSymbol();
    StockOHLCV start = monthlyBar(symbol, request.getFrom(), request.getConfig());
    StockOHLCV end = monthlyBar(symbol, request.getTo(), request.getConfig());
    double startPx = start == null ? 1.0 : start.getClose().doubleValue();
    double endPx = end == null ? startPx : end.getClose().doubleValue();
    return new double[] {startPx, endPx};
  }

  private static OpenPosition toPosition(
      PendingEntry entry, LocalDate entryDate, double entryPrice, double stop, long qty) {
    return OpenPosition.builder()
        .symbol(entry.getSymbol())
        .signalDate(entry.getSignalDate())
        .entryDate(entryDate)
        .entryPrice(entryPrice)
        .quantity(qty)
        .initialStop(stop)
        .atrAtEntry(entry.getAtr())
        .highestCloseSinceEntry(entryPrice)
        .strategies(entry.getStrategies())
        .build();
  }

  private static PendingEntry toPending(StrategyEvaluation evaluation) {
    return PendingEntry.builder()
        .symbol(evaluation.getSymbol())
        .signalDate(evaluation.getSignalDate())
        .strategies(evaluation.getMatchingStrategies())
        .atr(evaluation.getMonthly().getAtr())
        .rankSlope(evaluation.getMonthly().emaSlopePercent())
        .rankAdx(evaluation.getMonthly().getAdx())
        .build();
  }

  static List<YearMonth> monthEnds(LocalDate from, LocalDate to) {
    List<YearMonth> months = new ArrayList<>();
    YearMonth cursor = YearMonth.from(from);
    YearMonth end = YearMonth.from(to);
    while (!cursor.isAfter(end)) {
      months.add(cursor);
      cursor = cursor.plusMonths(1);
    }
    return months;
  }
}
