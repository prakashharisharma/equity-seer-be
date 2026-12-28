package com.equityseer.service.strategy.mtf;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.type.MonthlyEntryStrategy;
import com.equityseer.type.TimeFrame;
import com.equityseer.type.TradingSignal;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service("mtfMultiTimeframeTradingStrategy")
@RequiredArgsConstructor
public class MultiTimeframeTradingStrategy {

  private final StockOHLCVService stockOHLCVService;
  private final TimeframeSnapshotFactory snapshotFactory;
  private final YearlyTrendAnalyzer yearlyTrendAnalyzer;
  private final QuarterlyTrendAnalyzer quarterlyTrendAnalyzer;
  private final MonthlyRegimeAnalyzer monthlyRegimeAnalyzer;
  private final MonthlyEntryAnalyzer monthlyEntryAnalyzer;
  private final MonthlyFilterEvaluator monthlyFilterEvaluator;

  public StrategyEvaluation evaluate(
      String symbol, LocalDate signalDate, MultiTimeframeStrategyConfig config) {
    Optional<TimeframeSnapshot> monthly = monthlySnapshot(symbol, signalDate, config);
    Optional<TimeframeSnapshot> quarterly = quarterlySnapshot(symbol, signalDate, config);
    Optional<TimeframeSnapshot> yearly = yearlySnapshot(symbol, signalDate, config);
    if (monthly.isEmpty() || quarterly.isEmpty() || yearly.isEmpty()) {
      return insufficient(symbol, signalDate);
    }
    return evaluateSnapshots(
        symbol, signalDate, config, monthly.get(), quarterly.get(), yearly.get());
  }

  public StrategyEvaluation evaluateSnapshots(
      String symbol,
      LocalDate signalDate,
      MultiTimeframeStrategyConfig config,
      TimeframeSnapshot monthly,
      TimeframeSnapshot quarterly,
      TimeframeSnapshot yearly) {
    TrendFilterResult yearlyTrend = yearlyTrendAnalyzer.analyze(yearly, config);
    TrendFilterResult quarterlyTrend = quarterlyTrendAnalyzer.analyze(quarterly, config);
    RegimeResult regime = monthlyRegimeAnalyzer.analyze(monthly, config);
    boolean monthlyFilter = monthlyFilterEvaluator.passes(monthly, config);
    EnumSet<MonthlyEntryStrategy> entries = monthlyEntryAnalyzer.evaluate(monthly, config);
    boolean buy =
        yearlyTrend.isBullish()
            && quarterlyTrend.isBullish()
            && monthlyFilter
            && !entries.isEmpty();
    return StrategyEvaluation.builder()
        .symbol(symbol)
        .signalDate(signalDate)
        .signal(toSignal(yearlyTrend.isBullish(), quarterlyTrend.isBullish(), buy, entries.size()))
        .yearlyBullish(yearlyTrend.isBullish())
        .quarterlyBullish(quarterlyTrend.isBullish())
        .monthlyFilterPassed(monthlyFilter)
        .matchingStrategies(entries)
        .monthly(monthly)
        .yearlyTrend(yearlyTrend)
        .quarterlyTrend(quarterlyTrend)
        .monthlyRegime(regime)
        .build();
  }

  private Optional<TimeframeSnapshot> monthlySnapshot(
      String symbol, LocalDate signalDate, MultiTimeframeStrategyConfig config) {
    LocalDate asOf = CompletedCandleSelector.completedMonthlyEnd(signalDate);
    List<StockOHLCV> data =
        stockOHLCVService.get(symbol, TimeFrame.MONTHLY, config.getMonthlyFetchCount(), asOf);
    return snapshotFactory.create(symbol, data, config);
  }

  private Optional<TimeframeSnapshot> quarterlySnapshot(
      String symbol, LocalDate signalDate, MultiTimeframeStrategyConfig config) {
    LocalDate asOf =
        CompletedCandleSelector.completedQuarterlyEnd(
            signalDate, config.isUseRunningHigherTimeframes());
    List<StockOHLCV> data =
        stockOHLCVService.get(symbol, TimeFrame.QUARTERLY, config.getQuarterlyFetchCount(), asOf);
    return snapshotFactory.create(symbol, data, config);
  }

  private Optional<TimeframeSnapshot> yearlySnapshot(
      String symbol, LocalDate signalDate, MultiTimeframeStrategyConfig config) {
    LocalDate asOf =
        CompletedCandleSelector.completedYearlyEnd(
            signalDate, config.isUseRunningHigherTimeframes());
    List<StockOHLCV> data =
        stockOHLCVService.get(symbol, TimeFrame.YEARLY, config.getYearlyFetchCount(), asOf);
    return snapshotFactory.create(symbol, data, config);
  }

  private static StrategyEvaluation insufficient(String symbol, LocalDate signalDate) {
    return StrategyEvaluation.builder()
        .symbol(symbol)
        .signalDate(signalDate)
        .signal(TradingSignal.AVOID)
        .matchingStrategies(EnumSet.noneOf(MonthlyEntryStrategy.class))
        .build();
  }

  private static TradingSignal toSignal(
      boolean yearlyBullish, boolean quarterlyBullish, boolean buy, int strategyCount) {
    if (!yearlyBullish || !quarterlyBullish) {
      return TradingSignal.AVOID;
    }
    if (!buy) {
      return TradingSignal.HOLD;
    }
    return strategyCount > 1 ? TradingSignal.STRONG_BUY : TradingSignal.BUY;
  }
}
