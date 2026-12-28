package com.equityseer.service.engine.signal;

import static com.equityseer.service.engine.EngineTestData.snapshot;
import static com.equityseer.service.engine.EngineTestData.week;
import static com.equityseer.service.engine.EngineTestData.zone;
import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.config.engine.EngineConfig;
import com.equityseer.modal.engine.IndicatorValues;
import com.equityseer.modal.engine.PriceZone;
import com.equityseer.type.TimeFrame;
import com.equityseer.type.engine.ZoneStatus;
import com.equityseer.type.engine.ZoneType;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class WeeklyStrategiesTest {

  private static final LocalDate PREVIOUS = LocalDate.of(2026, 6, 8);
  private static final LocalDate CURRENT = LocalDate.of(2026, 6, 15);
  private static final PriceZone MONTHLY_RESISTANCE =
      zone(ZoneType.RESISTANCE, TimeFrame.MONTHLY, 98, 100, 70);

  private final EngineConfig config = EngineConfig.defaults();
  private final BreakoutStrategy breakout = new BreakoutStrategy();
  private final EmaPullbackStrategy pullback = new EmaPullbackStrategy();
  private final SupportReversalStrategy reversal = new SupportReversalStrategy();

  @Test
  void breakoutThroughActiveResistanceOnVolume() {
    StrategyOutcome outcome =
        breakout.evaluate(
            snapshot(breakoutWeek(103, 2.0), previous(97, 99), List.of(MONTHLY_RESISTANCE)),
            config);

    assertThat(outcome.triggered()).isTrue();
    assertThat(outcome.candidate().structuralLevel()).isEqualTo(98.0);
    assertThat(outcome.candidate().triggerZone()).isEqualTo(MONTHLY_RESISTANCE);
    assertThat(outcome.candidate().quality()).isBetween(0.0, 1.0);
  }

  @Test
  void breakoutThroughWeeklyZoneInvalidatedThisWeek() {
    PriceZone invalidated =
        new PriceZone(
            ZoneType.RESISTANCE,
            TimeFrame.WEEKLY,
            98,
            100,
            99,
            3,
            3,
            60,
            null,
            null,
            null,
            ZoneStatus.INVALIDATED,
            CURRENT);

    assertThat(
            breakout
                .evaluate(
                    snapshot(breakoutWeek(103, 2.0), previous(97, 99), List.of(invalidated)),
                    config)
                .triggered())
        .isTrue();
  }

  @Test
  void breakoutDeclinesWithoutVolumeOrWhenOverextended() {
    StrategyOutcome weakVolume =
        breakout.evaluate(
            snapshot(breakoutWeek(103, 1.1), previous(97, 99), List.of(MONTHLY_RESISTANCE)),
            config);
    StrategyOutcome extended =
        breakout.evaluate(
            snapshot(breakoutWeek(107, 2.0), previous(97, 99), List.of(MONTHLY_RESISTANCE)),
            config);

    assertThat(weakVolume.triggered()).isFalse();
    assertThat(weakVolume.reasons()).anyMatch(reason -> reason.contains("volume"));
    assertThat(extended.triggered()).isFalse();
    assertThat(extended.reasons()).anyMatch(reason -> reason.contains("ATR above"));
  }

  @Test
  void breakoutNeedsPreviousCloseBelowTheZone() {
    StrategyOutcome outcome =
        breakout.evaluate(
            snapshot(breakoutWeek(103, 2.0), previous(101, 103), List.of(MONTHLY_RESISTANCE)),
            config);

    assertThat(outcome.triggered()).isFalse();
  }

  @Test
  void pullbackToRisingEma20() {
    StrategyOutcome outcome =
        pullback.evaluate(snapshot(pullbackWeek(100.5), previousWithEma(99), List.of()), config);

    assertThat(outcome.triggered()).isTrue();
    assertThat(outcome.candidate().structuralLevel()).isEqualTo(100.5);
  }

  @Test
  void pullbackDeclinesWhenLowStaysAwayOrEma20Falls() {
    assertThat(
            pullback
                .evaluate(snapshot(pullbackWeek(103), previousWithEma(99), List.of()), config)
                .reasons())
        .anyMatch(reason -> reason.contains("did not reach EMA20"));
    assertThat(
            pullback
                .evaluate(snapshot(pullbackWeek(100.5), previousWithEma(101), List.of()), config)
                .reasons())
        .contains("EMA20 not rising");
  }

  @Test
  void reversalAtSupportWithCloseAbovePreviousHigh() {
    PriceZone support = zone(ZoneType.SUPPORT, TimeFrame.WEEKLY, 95, 97, 65);
    IndicatorValues week = week(CURRENT, 97, 101, 95.5, 100.5, 98.0, 96.0, 3, 50, 1.5);

    StrategyOutcome outcome =
        reversal.evaluate(snapshot(week, previous(98, 100), List.of(support)), config);

    assertThat(outcome.triggered()).isTrue();
    assertThat(outcome.candidate().structuralLevel()).isEqualTo(95.0);
  }

  @Test
  void reversalDeclinesOnRedCandleOrWithoutSupport() {
    PriceZone support = zone(ZoneType.SUPPORT, TimeFrame.WEEKLY, 95, 97, 65);
    IndicatorValues red = week(CURRENT, 101, 102, 95.5, 98, 98.0, 96.0, 3, 50, 1.5);
    IndicatorValues green = week(CURRENT, 97, 101, 95.5, 100.5, 98.0, 96.0, 3, 50, 1.5);

    assertThat(
            reversal.evaluate(snapshot(red, previous(98, 100), List.of(support)), config).reasons())
        .contains("weekly candle not green");
    assertThat(reversal.evaluate(snapshot(green, previous(98, 100), List.of()), config).triggered())
        .isFalse();
  }

  private static IndicatorValues breakoutWeek(double close, double volumeRatio) {
    return week(CURRENT, 98, close + 0.5, 97.5, close, 95.0, 90.0, 4, 65, volumeRatio);
  }

  private static IndicatorValues pullbackWeek(double low) {
    return week(CURRENT, Math.max(low, 100), 106, low, 105, 100.0, 92.0, 4, 55, 1.0);
  }

  private static IndicatorValues previous(double close, double high) {
    return week(PREVIOUS, close - 1, high, close - 2, close, 95.0, 90.0, 4, 55, 1.0);
  }

  private static IndicatorValues previousWithEma(double ema20) {
    return week(PREVIOUS, 104, 107, 103, 106, ema20, 91.0, 4, 60, 1.0);
  }
}
