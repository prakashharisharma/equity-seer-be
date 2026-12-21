package com.equityseer.service.strategy.mtf;

import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.type.MonthlyEntryStrategy;
import java.util.EnumSet;
import org.junit.jupiter.api.Test;

class MonthlyEntryAnalyzerTest {

  private final MonthlyEntryAnalyzer analyzer = new MonthlyEntryAnalyzer();
  private final MultiTimeframeStrategyConfig config =
      MultiTimeframeStrategyConfig.builder().build();

  @Test
  void emaCrossover_triggersWhenFastCrossesAboveSlowAndCloseAboveFast() {
    TimeframeSnapshot snapshot = OhlcvTestData.snapshot(100, 99, 100, 110, 98, 105, 100, 103);
    assertThat(analyzer.isBullishCrossover(snapshot, config)).isTrue();
    assertThat(analyzer.evaluate(snapshot, config))
        .contains(MonthlyEntryStrategy.EMA_BULLISH_CROSSOVER);
  }

  @Test
  void emaCrossover_doesNotTriggerWhenAlreadyAbove() {
    TimeframeSnapshot snapshot = OhlcvTestData.snapshot(100, 99, 100, 110, 104, 105, 100, 103);
    assertThat(analyzer.isBullishCrossover(snapshot, config)).isFalse();
  }

  @Test
  void bullishReversal_triggersAfterRedThenGreenCloseAboveEma5() {
    TimeframeSnapshot snapshot = OhlcvTestData.snapshot(110, 100, 100, 108, 102, 104, 101, 103);
    assertThat(analyzer.isBullishReversal(snapshot, config)).isTrue();
  }

  @Test
  void bullishReversal_doesNotRequirePreviousCloseBelowEma5() {
    TimeframeSnapshot snapshot = OhlcvTestData.snapshot(110, 106, 100, 108, 100, 104, 99, 103);
    assertThat(snapshot.prevClose()).isGreaterThan(snapshot.getPrevEma5());
    assertThat(analyzer.isBullishReversal(snapshot, config)).isTrue();
  }

  @Test
  void bullishContinuation_requiresPriorBullishEmaAndPullbackRecovery() {
    TimeframeSnapshot snapshot = OhlcvTestData.snapshot(110, 100, 101, 108, 105, 106, 100, 104);
    assertThat(analyzer.isBullishContinuation(snapshot)).isTrue();
  }

  @Test
  void bullishContinuation_falseWhenPreviousEmaNotBullish() {
    TimeframeSnapshot snapshot = OhlcvTestData.snapshot(110, 100, 101, 108, 99, 106, 100, 104);
    assertThat(analyzer.isBullishContinuation(snapshot)).isFalse();
  }

  @Test
  void evaluate_canMatchMultipleStrategiesTogether() {
    TimeframeSnapshot snapshot = OhlcvTestData.snapshot(110, 100, 101, 108, 99, 106, 100, 104);
    EnumSet<MonthlyEntryStrategy> matches = analyzer.evaluate(snapshot, config);
    assertThat(matches)
        .contains(
            MonthlyEntryStrategy.EMA_BULLISH_CROSSOVER, MonthlyEntryStrategy.BULLISH_REVERSAL);
  }
}
