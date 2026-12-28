package com.equityseer.service.engine.signal;

import static com.equityseer.service.engine.EngineTestData.snapshot;
import static com.equityseer.service.engine.EngineTestData.trend;
import static com.equityseer.service.engine.EngineTestData.week;
import static com.equityseer.service.engine.EngineTestData.zone;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.equityseer.config.engine.EngineConfig;
import com.equityseer.modal.engine.IndicatorValues;
import com.equityseer.modal.engine.MultiTimeframeSnapshot;
import com.equityseer.modal.engine.PriceZone;
import com.equityseer.modal.engine.SignalEvaluation;
import com.equityseer.modal.engine.TradeSignal;
import com.equityseer.modal.engine.TrendAssessment;
import com.equityseer.service.engine.risk.StopLossService;
import com.equityseer.type.TimeFrame;
import com.equityseer.type.engine.EntryStrategy;
import com.equityseer.type.engine.SetupStatus;
import com.equityseer.type.engine.TradeDirection;
import com.equityseer.type.engine.TrendDirection;
import com.equityseer.type.engine.ZoneType;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class SignalServiceTest {

  private static final LocalDate PREVIOUS = LocalDate.of(2026, 6, 8);
  private static final LocalDate CURRENT = LocalDate.of(2026, 6, 15);
  private static final IndicatorValues BREAKOUT_WEEK =
      week(CURRENT, 98, 103.5, 97.5, 103, 95.0, 90.0, 4, 65, 2.0);
  private static final IndicatorValues PREVIOUS_WEEK =
      week(PREVIOUS, 96, 99, 95, 97, 95.0, 90.0, 4, 55, 1.0);
  private static final PriceZone RESISTANCE =
      zone(ZoneType.RESISTANCE, TimeFrame.MONTHLY, 98, 100, 70);

  private final EngineConfig config = EngineConfig.defaults();
  private final SignalService service =
      new SignalService(
          List.of(new BreakoutStrategy(), new EmaPullbackStrategy(), new SupportReversalStrategy()),
          new StopLossService(),
          new SignalScoringService());

  @Test
  void breakoutProducesExplainedLongSignal() {
    SignalEvaluation evaluation =
        service.evaluate(snapshot(BREAKOUT_WEEK, PREVIOUS_WEEK, List.of(RESISTANCE)), null, config);

    assertThat(evaluation.hasSignal()).isTrue();
    TradeSignal signal = evaluation.signals().get(0);
    assertThat(signal.strategy()).isEqualTo(EntryStrategy.BREAKOUT);
    assertThat(signal.direction()).isEqualTo(TradeDirection.LONG);
    assertThat(signal.referencePrice()).isEqualTo(103.0);
    assertThat(signal.stop().stop()).isCloseTo(97.0, within(1e-9));
    assertThat(signal.targetPrice()).isCloseTo(103 + 2 * 6, within(1e-9));
    assertThat(signal.rewardToRisk()).isNull();
    assertThat(signal.score().total()).isBetween(0.0, 100.0);
    assertThat(signal.reasons()).isNotEmpty();
    assertThat(evaluation.reasons())
        .anyMatch(reason -> reason.startsWith("EMA_PULLBACK"))
        .anyMatch(reason -> reason.startsWith("SUPPORT_REVERSAL"));
  }

  @Test
  void nearbyResistanceRejectsSignalOnRewardToRisk() {
    PriceZone overhead = zone(ZoneType.RESISTANCE, TimeFrame.QUARTERLY, 106, 108, 80);

    SignalEvaluation evaluation =
        service.evaluate(
            snapshot(BREAKOUT_WEEK, PREVIOUS_WEEK, List.of(RESISTANCE, overhead)), null, config);

    assertThat(evaluation.hasSignal()).isFalse();
    assertThat(evaluation.reasons()).anyMatch(reason -> reason.contains("reward/risk 0.50"));
  }

  @Test
  void gateBlocksBeforeStrategiesRun() {
    MultiTimeframeSnapshot base = snapshot(BREAKOUT_WEEK, PREVIOUS_WEEK, List.of(RESISTANCE));
    MultiTimeframeSnapshot noSetup = copy(base, base.yearly(), base.quarterly(), null);
    MultiTimeframeSnapshot bearishYear =
        copy(
            base,
            trend(TimeFrame.YEARLY, TrendDirection.BEARISH),
            base.quarterly(),
            SetupStatus.ACTIVE);

    assertThat(SignalService.gate(base, config)).isEmpty();
    assertThat(service.evaluate(noSetup, null, config).reasons())
        .containsExactly("monthly setup absent");
    assertThat(service.evaluate(bearishYear, null, config).reasons())
        .containsExactly("yearly trend BEARISH");
  }

  @Test
  void insufficientYearlyHistoryPassesUnderFallbackPolicy() {
    MultiTimeframeSnapshot base = snapshot(BREAKOUT_WEEK, PREVIOUS_WEEK, List.of(RESISTANCE));
    MultiTimeframeSnapshot young =
        copy(
            base,
            TrendAssessment.insufficient(TimeFrame.YEARLY, "short history"),
            base.quarterly(),
            SetupStatus.ACTIVE);

    assertThat(SignalService.gate(young, config)).isEmpty();
  }

  private static MultiTimeframeSnapshot copy(
      MultiTimeframeSnapshot base,
      TrendAssessment yearly,
      TrendAssessment quarterly,
      SetupStatus status) {
    return new MultiTimeframeSnapshot(
        base.symbol(),
        base.asOf(),
        base.universe(),
        yearly,
        quarterly,
        base.monthlySetup(),
        status,
        base.weekly(),
        base.previousWeekly(),
        base.monthly(),
        base.zones(),
        base.relativeStrength());
  }
}
