package com.equityseer.service.strategy.mtf;

import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.service.technical.TechnicalAnalysisService;
import com.equityseer.type.MonthlyEntryStrategy;
import com.equityseer.type.TradingSignal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MultiTimeframeTradingStrategyTest {

  @Mock private StockOHLCVService stockOHLCVService;
  @Mock private TimeframeSnapshotFactory snapshotFactory;
  @Mock private TechnicalAnalysisService technicalAnalysisService;

  private final YearlyTrendAnalyzer yearlyTrendAnalyzer = new YearlyTrendAnalyzer();
  private final QuarterlyTrendAnalyzer quarterlyTrendAnalyzer = new QuarterlyTrendAnalyzer();
  private final MonthlyRegimeAnalyzer monthlyRegimeAnalyzer = new MonthlyRegimeAnalyzer();
  private final MonthlyEntryAnalyzer monthlyEntryAnalyzer = new MonthlyEntryAnalyzer();
  private final MonthlyFilterEvaluator monthlyFilterEvaluator = new MonthlyFilterEvaluator();

  @InjectMocks private MultiTimeframeTradingStrategy unused;

  @Test
  void buySignal_requiresYearlyAndQuarterlyAndAtLeastOneMonthlyStrategy() {
    MultiTimeframeTradingStrategy strategy = realStrategy();
    TimeframeSnapshot monthly = OhlcvTestData.snapshot(110, 100, 101, 108, 99, 106, 100, 104);
    TimeframeSnapshot higher = bullishHigherTimeframe();
    StrategyEvaluation evaluation =
        strategy.evaluateSnapshots(
            "TCS",
            java.time.LocalDate.of(2026, 7, 31),
            MultiTimeframeStrategyConfig.builder().build(),
            monthly,
            higher,
            higher);
    assertThat(evaluation.isYearlyBullish()).isTrue();
    assertThat(evaluation.isQuarterlyBullish()).isTrue();
    assertThat(evaluation.getMatchingStrategies()).isNotEmpty();
    assertThat(evaluation.getSignal()).isIn(TradingSignal.BUY, TradingSignal.STRONG_BUY);
  }

  @Test
  void noBuy_whenYearlyNotBullish() {
    MultiTimeframeTradingStrategy strategy = realStrategy();
    TimeframeSnapshot monthly = OhlcvTestData.snapshot(110, 100, 101, 108, 99, 106, 100, 104);
    TimeframeSnapshot yearly = OhlcvTestData.snapshot(100, 90, 90, 80, 85, 82, 88, 90, 10, 5);
    TimeframeSnapshot quarterly = bullishHigherTimeframe();
    StrategyEvaluation evaluation =
        strategy.evaluateSnapshots(
            "TCS",
            java.time.LocalDate.of(2026, 7, 31),
            MultiTimeframeStrategyConfig.builder().build(),
            monthly,
            quarterly,
            yearly);
    assertThat(evaluation.getSignal()).isEqualTo(TradingSignal.AVOID);
    assertThat(evaluation.isBuy()).isFalse();
  }

  @Test
  void multipleStrategies_areRecordedOnOneEvaluation() {
    MultiTimeframeTradingStrategy strategy = realStrategy();
    TimeframeSnapshot monthly = OhlcvTestData.snapshot(110, 100, 101, 108, 99, 106, 100, 104);
    TimeframeSnapshot higher = bullishHigherTimeframe();
    StrategyEvaluation evaluation =
        strategy.evaluateSnapshots(
            "TCS",
            java.time.LocalDate.of(2026, 7, 31),
            MultiTimeframeStrategyConfig.builder().build(),
            monthly,
            higher,
            higher);
    assertThat(evaluation.getMatchingStrategies().size()).isGreaterThanOrEqualTo(2);
    assertThat(evaluation.getMatchingStrategies())
        .contains(
            MonthlyEntryStrategy.EMA_BULLISH_CROSSOVER, MonthlyEntryStrategy.BULLISH_REVERSAL);
  }

  private MultiTimeframeTradingStrategy realStrategy() {
    return new MultiTimeframeTradingStrategy(
        stockOHLCVService,
        snapshotFactory,
        yearlyTrendAnalyzer,
        quarterlyTrendAnalyzer,
        monthlyRegimeAnalyzer,
        monthlyEntryAnalyzer,
        monthlyFilterEvaluator);
  }

  private static TimeframeSnapshot bullishHigherTimeframe() {
    return OhlcvTestData.snapshot(100, 110, 110, 120, 100, 110, 90, 100, 30, 5);
  }
}
