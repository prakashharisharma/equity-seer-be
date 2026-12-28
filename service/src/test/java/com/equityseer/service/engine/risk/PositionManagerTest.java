package com.equityseer.service.engine.risk;

import static com.equityseer.service.engine.EngineTestData.candle;
import static com.equityseer.service.engine.EngineTestData.week;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.equityseer.config.engine.RiskConfig;
import com.equityseer.modal.engine.ExitFill;
import com.equityseer.modal.engine.PositionState;
import com.equityseer.modal.engine.StopDecision;
import com.equityseer.modal.engine.TradeSignal;
import com.equityseer.type.engine.EntryStrategy;
import com.equityseer.type.engine.ExitReason;
import com.equityseer.type.engine.TradeDirection;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class PositionManagerTest {

  private static final LocalDate MONDAY = LocalDate.of(2026, 6, 22);

  private final PositionManager manager = new PositionManager();
  private final RiskConfig config = RiskConfig.defaults();
  private final TradeSignal signal = signal();

  @Test
  void entryAtNextOpenUnlessItGapsThroughLimits() {
    assertThat(manager.entryPrice(signal, day(101, 102, 100, 101), config)).hasValue(101.0);
    assertThat(manager.entryPrice(signal, day(89, 90, 88, 89), config)).isEmpty();
    assertThat(manager.entryPrice(signal, day(106, 107, 105, 106), config)).isEmpty();
  }

  @Test
  void openRebasesTargetOnActualFill() {
    PositionState position = manager.open(signal, MONDAY, 101, 100, config);

    assertThat(position.stop()).isEqualTo(90.0);
    assertThat(position.targetPrice()).isCloseTo(101 + 2 * 11, within(1e-9));
    assertThat(position.quantity()).isEqualTo(100);
  }

  @Test
  void stopHitFillsAtStop() {
    SessionResult result = manager.onSession(position(), day(95, 96, 89, 92), config);

    assertThat(result.position().isOpen()).isFalse();
    assertThat(result.fills())
        .singleElement()
        .satisfies(
            fill -> {
              assertThat(fill.price()).isEqualTo(90.0);
              assertThat(fill.reason()).isEqualTo(ExitReason.INITIAL_STOP);
              assertThat(fill.gapped()).isFalse();
            });
  }

  @Test
  void gapBelowStopFillsAtOpen() {
    SessionResult result = manager.onSession(position(), day(85, 87, 84, 86), config);

    ExitFill fill = result.fills().get(0);
    assertThat(fill.price()).isEqualTo(85.0);
    assertThat(fill.gapped()).isTrue();
    assertThat(fill.quantity()).isEqualTo(100);
  }

  @Test
  void targetSellsHalfOnce() {
    SessionResult first = manager.onSession(position(), day(110, 121, 109, 118), config);
    SessionResult second = manager.onSession(first.position(), day(118, 125, 117, 124), config);

    assertThat(first.fills())
        .singleElement()
        .satisfies(
            fill -> {
              assertThat(fill.price()).isEqualTo(120.0);
              assertThat(fill.quantity()).isEqualTo(50);
              assertThat(fill.reason()).isEqualTo(ExitReason.PARTIAL_PROFIT);
            });
    assertThat(first.position().quantity()).isEqualTo(50);
    assertThat(first.position().partialTaken()).isTrue();
    assertThat(second.fills()).isEmpty();
  }

  @Test
  void gapAboveTargetSellsHalfAtOpen() {
    SessionResult result = manager.onSession(position(), day(125, 126, 123, 124), config);

    assertThat(result.fills().get(0).price()).isEqualTo(125.0);
    assertThat(result.fills().get(0).gapped()).isTrue();
  }

  @Test
  void stopAssumedBeforeTargetWhenBothTouchedInOneSession() {
    SessionResult result = manager.onSession(position(), day(100, 121, 89, 100), config);

    assertThat(result.fills())
        .singleElement()
        .extracting(ExitFill::reason)
        .isEqualTo(ExitReason.INITIAL_STOP);
  }

  @Test
  void trailingStopFollowsHighestWeeklyCloseAndNeverFalls() {
    PositionState raised = manager.onWeekClose(position(), weekly(130, 5), config);
    PositionState afterDip = manager.onWeekClose(raised, weekly(120, 5), config);

    assertThat(raised.stop()).isCloseTo(115.0, within(1e-9));
    assertThat(afterDip.stop()).isCloseTo(115.0, within(1e-9));
    assertThat(afterDip.highestWeeklyClose()).isEqualTo(130.0);
    assertThat(PositionManager.stopReason(afterDip)).isEqualTo(ExitReason.TRAILING_STOP);
  }

  @Test
  void breakevenAfterPartialAtWeeklyClose() {
    PositionState partial = position().afterSale(50, true);

    PositionState next = manager.onWeekClose(partial, weekly(108, 6), config);

    assertThat(next.stop()).isEqualTo(100.0);
    assertThat(PositionManager.stopReason(next)).isEqualTo(ExitReason.BREAKEVEN_STOP);
  }

  @Test
  void singleSharePositionSkipsPartial() {
    PositionState one =
        new PositionState(
            "TEST", EntryStrategy.BREAKOUT, MONDAY, 100, 90, 90, 120, 1, 1, false, 100);

    assertThat(PositionManager.partialQuantity(one, config)).isZero();
  }

  private PositionState position() {
    return new PositionState(
        "TEST", EntryStrategy.BREAKOUT, MONDAY, 100, 90, 90, 120, 100, 100, false, 100);
  }

  private static com.equityseer.entity.stock.StockOHLCV day(
      double open, double high, double low, double close) {
    return candle(MONDAY.plusDays(1), open, high, low, close, 1000);
  }

  private static com.equityseer.modal.engine.IndicatorValues weekly(double close, double atr) {
    return week(MONDAY, close, close, close, close, null, null, atr, 50, 1.0);
  }

  private static TradeSignal signal() {
    return new TradeSignal(
        "TEST",
        MONDAY.minusWeeks(1),
        MONDAY.minusDays(1),
        EntryStrategy.BREAKOUT,
        TradeDirection.LONG,
        100,
        new StopDecision(100, 92, 91, 4, 90, "structural", null),
        120,
        null,
        null,
        null,
        null,
        null,
        List.of());
  }
}
