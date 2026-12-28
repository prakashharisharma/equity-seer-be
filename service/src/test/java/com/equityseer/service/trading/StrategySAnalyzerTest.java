package com.equityseer.service.trading;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class StrategySAnalyzerTest {

  @Test
  void ema5ReclaimRequiresCrossFromBelow() {
    assertThat(StrategySAnalyzer.ema5Reclaim(98, 100, 102, 101)).isTrue();
    assertThat(StrategySAnalyzer.ema5Reclaim(100, 100, 102, 101)).isFalse();
    assertThat(StrategySAnalyzer.ema5Reclaim(98, 100, 101, 101)).isFalse();
  }

  @Test
  void ema5SlopeChangeRequiresDownThenUp() {
    assertThat(StrategySAnalyzer.ema5SlopeChange(102, 100, 101)).isTrue();
    assertThat(StrategySAnalyzer.ema5SlopeChange(102, 101, 100)).isFalse();
    assertThat(StrategySAnalyzer.ema5SlopeChange(100, 100, 101)).isFalse();
  }

  @Test
  void closeAbovePrevWeekHighRequiresStrictClose() {
    assertThat(StrategySAnalyzer.closeAbovePrevWeekHigh(111, 110)).isTrue();
    assertThat(StrategySAnalyzer.closeAbovePrevWeekHigh(110, 110)).isFalse();
    assertThat(StrategySAnalyzer.closeAbovePrevWeekHigh(109, 110)).isFalse();
  }
}
