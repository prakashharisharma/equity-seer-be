package com.equityseer.service.strategy.mtf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class IndicatorMathTest {

  @Test
  void emaSlopePercent_matchesSpecifiedFormula() {
    assertThat(IndicatorMath.emaSlopePercent(105, 100)).isCloseTo(5.0, within(0.0001));
  }

  @Test
  void emaSlopePercent_returnsNeutralWhenPreviousInvalid() {
    assertThat(IndicatorMath.emaSlopePercent(105, 0)).isEqualTo(0.0);
    assertThat(IndicatorMath.emaSlopePercent(105, Double.NaN)).isEqualTo(0.0);
  }

  @Test
  void emaSeparationPercent_usesAbsoluteDifferenceOverClose() {
    assertThat(IndicatorMath.emaSeparationPercent(102, 100, 100)).isCloseTo(2.0, within(0.0001));
  }
}
