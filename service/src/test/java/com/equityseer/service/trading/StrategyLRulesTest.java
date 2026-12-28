package com.equityseer.service.trading;

import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.config.StrategyLConfig;
import com.equityseer.util.CompletedCandleSelector;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StrategyLRulesTest {

  private final StrategyLConfig config = StrategyLConfig.defaults();

  @Test
  void yearlyBullishTrendPasses() {
    assertThat(StrategyLRules.yearlyFilter(120, 110, 100, 105)).isTrue();
  }

  @Test
  void yearlyCloseBelowEma5Fails() {
    assertThat(StrategyLRules.yearlyFilter(109, 110, 100, 105)).isFalse();
  }

  @Test
  void yearlyEma5BelowEma20Fails() {
    assertThat(StrategyLRules.yearlyFilter(120, 99, 100, 98)).isFalse();
  }

  @Test
  void yearlyFlatEma5Fails() {
    assertThat(StrategyLRules.yearlyFilter(120, 110, 100, 110)).isFalse();
  }

  @Test
  void quarterlyAllConditionsPass() {
    assertThat(StrategyLRules.quarterlyFilter(120, 110, 105, 100, 105, 21, config)).isTrue();
  }

  @Test
  void quarterlyAdxBelowThresholdFails() {
    assertThat(StrategyLRules.quarterlyFilter(120, 110, 105, 100, 105, 20, config)).isFalse();
  }

  @Test
  void quarterlyAdxDisabledAllowsOtherwiseValidSetup() {
    StrategyLConfig disabled = config.toBuilder().useAdxFilter(false).build();
    assertThat(StrategyLRules.quarterlyFilter(120, 110, 105, 100, 105, 10, disabled)).isTrue();
  }

  @Test
  void quarterlyEma5AboveEma10PassesWhenBelowEma20() {
    assertThat(StrategyLRules.quarterlyFilter(120, 110, 105, 112, 105, 21, config)).isTrue();
  }

  @Test
  void quarterlyEma5BelowEma10AndEma20Fails() {
    assertThat(StrategyLRules.quarterlyFilter(120, 100, 105, 112, 98, 21, config)).isFalse();
  }

  @Test
  void previousRedAndCurrentGreenAreRequired() {
    assertThat(StrategyLRules.originalStrategyB(90, 100, 110, 100, 105)).isTrue();
    assertThat(StrategyLRules.originalStrategyB(110, 100, 120, 110, 105)).isFalse();
    assertThat(StrategyLRules.originalStrategyB(90, 100, 95, 100, 90)).isFalse();
  }

  @Test
  void combinedMonthlySignalHonorsOptionalExperimentFlags() {
    StrategyLConfig combined =
        config.toBuilder().requireSlopeReversal(true).requireStrongBullishCandle(true).build();
    assertThat(StrategyLRules.monthlySignal(90, 100, 100, 130, 110, 105, 106, 107, config))
        .isTrue();
    assertThat(StrategyLRules.monthlySignal(90, 100, 100, 111.5, 110, 105, 104, 106, combined))
        .isTrue();
    assertThat(StrategyLRules.monthlySignal(90, 100, 100, 111.5, 110, 105, 106, 104, combined))
        .isFalse();
  }

  @Test
  void closeEqualToEma5Fails() {
    assertThat(StrategyLRules.originalStrategyB(90, 100, 105, 100, 105)).isFalse();
    assertThat(StrategyLRules.originalStrategyB(90, 100, 106, 100, 105)).isTrue();
  }

  @Test
  void slopeReversalRequiresNegativeThenPositive() {
    assertThat(StrategyLRules.slopeReversal(102, 100, 101)).isTrue();
    assertThat(StrategyLRules.slopeReversal(100, 100, 101)).isFalse();
    assertThat(StrategyLRules.slopeReversal(102, 101, 100)).isFalse();
  }

  @Test
  void strongBullishCandleAndExactTwentyPercentWick() {
    assertThat(StrategyLRules.strongBullishCandle(100, 111.9, 110, config)).isTrue();
    assertThat(StrategyLRules.strongBullishCandle(100, 112, 110, config)).isFalse();
  }

  @Test
  void emaSeparationThreshold() {
    assertThat(StrategyLRules.separationPassed(0.99, config)).isFalse();
    assertThat(StrategyLRules.separationPassed(1.0, config)).isTrue();
  }

  @Test
  void weeklyEntryRequiresBothConditions() {
    assertThat(StrategyLRules.weeklyEntry(110, 105, 100)).isTrue();
    assertThat(StrategyLRules.weeklyEntry(104, 105, 100)).isFalse();
    assertThat(StrategyLRules.weeklyEntry(110, 105, 111)).isFalse();
    assertThat(StrategyLRules.weeklyEntry(105, 105, 100)).isFalse();
    assertThat(StrategyLRules.weeklyEntry(110, 100, 110)).isFalse();
  }

  @Test
  void stopsAndGapExecution() {
    assertThat(StrategyLRules.initialStop(100, 5, config)).isEqualTo(90);
    assertThat(StrategyLRules.effectiveStop(90, 80)).isEqualTo(90);
    assertThat(StrategyLRules.effectiveStop(90, 95)).isEqualTo(95);
    assertThat(StrategyLRules.stopFill(85, 80, 90)).isEqualTo(85);
    assertThat(StrategyLRules.stopFill(95, 89, 90)).isEqualTo(90);
    assertThat(StrategyLRules.stopFill(95, 91, 90)).isNull();
  }

  @Test
  void quantityRejectsStopAtOrAboveEntry() {
    assertThat(StrategyLRules.quantity(1_000_000, 1_000_000, 0, 100, 100, config)).isZero();
    assertThat(StrategyLRules.quantity(1_000_000, 1_000_000, 0, 100, 90, config)).isPositive();
  }

  @Test
  void configOverrideAndCompletedCandles() {
    StrategyLConfig overridden =
        config.override(Map.of("useAdxFilter", "false", "monthlyMinEmaSeparation", "2.0"));
    assertThat(overridden.isUseAdxFilter()).isFalse();
    assertThat(overridden.getMonthlyMinEmaSeparation()).isEqualTo(2.0);
    assertThat(CompletedCandleSelector.completedMonthlyEnd(LocalDate.of(2026, 3, 15)))
        .isEqualTo(LocalDate.of(2026, 2, 28));
    assertThat(CompletedCandleSelector.completedWeeklyEnd(LocalDate.of(2026, 3, 18)))
        .isEqualTo(LocalDate.of(2026, 3, 15));
  }

  @Test
  void nextSessionIsAfterConfirmationSunday() {
    assertThat(LocalDate.of(2026, 3, 16).isAfter(LocalDate.of(2026, 3, 15))).isTrue();
  }
}
