package com.equityseer.service.trading;

import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.config.MultiTimeframeStrategyConfig;
import com.equityseer.service.trading.MonthlyEntryAnalyzer.IndicatorPair;
import com.equityseer.service.trading.MonthlyEntryAnalyzer.MonthlyIndicators;
import com.equityseer.type.MonthlyEntryStrategy;
import org.junit.jupiter.api.Test;

class MonthlyEntryAnalyzerTest {

  private final MonthlyEntryAnalyzer analyzer = new MonthlyEntryAnalyzer(null, null, null);
  private final MultiTimeframeStrategyConfig config =
      MultiTimeframeStrategyConfig.builder().build();

  @Test
  void strategyA_triggersWhenEma5CrossesAboveEma20() {
    MonthlyIndicators indicators =
        indicators(106, 99, 105, 100, new IndicatorPair(108, 110), null, null);

    assertThat(analyzer.evaluateStrategyA(indicators, 110, 1.0, true, config)).isTrue();
    assertThat(analyzer.evaluateStrategies(indicators, 110, 100, 99, 101, 1.0, true, config))
        .contains(MonthlyEntryStrategy.EMA_BULLISH_CROSSOVER);
  }

  @Test
  void strategyA_doesNotTriggerWhenEma5AlreadyAboveEma20() {
    MonthlyIndicators indicators =
        indicators(104, 103, 105, 100, new IndicatorPair(108, 110), null, null);

    assertThat(analyzer.evaluateStrategyA(indicators, 110, 1.0, true, config)).isFalse();
  }

  @Test
  void strategyA_requiresPreviousEma5BelowPreviousEma50() {
    MonthlyIndicators belowEma50 =
        indicators(106, 99, 105, 100, new IndicatorPair(108, 110), null, null);
    MonthlyIndicators equalEma50 =
        indicators(106, 99, 105, 100, new IndicatorPair(108, 99), null, null);
    MonthlyIndicators aboveEma50 =
        indicators(106, 99, 105, 100, new IndicatorPair(108, 98), null, null);
    MonthlyIndicators missingEma50 = indicators(106, 99, 105, 100, null, null, null);

    assertThat(analyzer.evaluateStrategyA(belowEma50, 110, 1.0, true, config)).isTrue();
    assertThat(analyzer.evaluateStrategyA(equalEma50, 110, 1.0, true, config)).isFalse();
    assertThat(analyzer.evaluateStrategyA(aboveEma50, 110, 1.0, true, config)).isFalse();
    assertThat(analyzer.evaluateStrategyA(missingEma50, 110, 1.0, true, config)).isFalse();
  }

  @Test
  void strategyB_triggersOnEma20ReclaimAfterRedThenGreen() {
    MonthlyIndicators indicators = indicators(100, 99, 105, 106, null, null, null);

    assertThat(analyzer.evaluateStrategyB(indicators, 104, 108, 112, 107, 1.0, config)).isTrue();
  }

  @Test
  void strategyB_triggersOnSma200Reclaim() {
    MonthlyIndicators indicators =
        indicators(100, 99, 120, 119, null, null, new IndicatorPair(118, 117));

    assertThat(analyzer.evaluateStrategyB(indicators, 115, 116, 121, 114, 1.0, config)).isTrue();
  }

  @Test
  void strategyB_requiresCurrentGreenAndCloseAboveEma5() {
    MonthlyIndicators indicators = indicators(105, 99, 103, 106, null, null, null);

    assertThat(analyzer.evaluateStrategyB(indicators, 104, 108, 106, 110, 1.0, config)).isFalse();
    assertThat(analyzer.evaluateStrategyB(indicators, 104, 108, 104, 100, 1.0, config)).isFalse();
  }

  @Test
  void strategyB_requiresPreviousRedCandle() {
    MonthlyIndicators indicators = indicators(100, 99, 105, 106, null, null, null);

    assertThat(analyzer.evaluateStrategyB(indicators, 104, 100, 112, 107, 1.0, config)).isFalse();
  }

  @Test
  void strategyD_triggersWhenPrevCandleIsRed() {
    assertThat(analyzer.evaluateStrategyD(100, 100, 104, 95, 99, 110, 108)).isTrue();
  }

  @Test
  void strategyD_triggersWhenOnlyPrevPrevCandleIsRed() {
    assertThat(analyzer.evaluateStrategyD(100, 102, 104, 100, 99, 98, 101)).isTrue();
  }

  @Test
  void strategyD_rejectsMonthlyGainOfTwentyPercentOrMore() {
    assertThat(analyzer.evaluateStrategyD(100, 101, 120, 100, 95, 110, 108)).isFalse();
  }

  @Test
  void strategyD_requiresCloseMoreThanTwoPointFivePercentAboveEma5() {
    assertThat(analyzer.evaluateStrategyD(100, 100, 102.5, 95, 99, 110, 108)).isFalse();
    assertThat(analyzer.evaluateStrategyD(100, 100, 102.6, 95, 99, 110, 108)).isTrue();
  }

  @Test
  void strategyD_requiresPreviousCloseBelowPreviousEma5() {
    assertThat(analyzer.evaluateStrategyD(100, 99, 104, 100, 95, 110, 108)).isFalse();
  }

  @Test
  void strategyD_requiresPrevOrPrevPrevRedCandle() {
    assertThat(analyzer.evaluateStrategyD(100, 101, 104, 100, 99, 100, 99)).isFalse();
  }

  @Test
  void strategyB_requiresReclaimOfAtLeastOneMovingAverage() {
    MonthlyIndicators indicators = indicators(100, 99, 105, 106, null, null, null);

    assertThat(analyzer.evaluateStrategyB(indicators, 107, 108, 112, 107, 1.0, config)).isFalse();
  }

  private static MonthlyIndicators indicators(
      double curEma5,
      double prevEma5,
      double curEma20,
      double prevEma20,
      IndicatorPair ema50,
      IndicatorPair sma100,
      IndicatorPair sma200) {
    return new MonthlyIndicators(curEma5, prevEma5, curEma20, prevEma20, ema50, sma100, sma200);
  }
}
