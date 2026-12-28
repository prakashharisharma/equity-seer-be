package com.equityseer.service.technical;

import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.config.ResistanceConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.ResistanceLevel;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ResistanceServiceTest {

  private static final String SYMBOL = "TEST";
  private static final double RESISTANCE = 100.0;
  private static final double TOLERANCE = 1.0;
  private static final LocalDate START = LocalDate.of(2024, 1, 1);

  private final ResistanceService service = new ResistanceService();

  @Test
  void touch_highExactlyAtResistanceIsValid() {
    assertThat(service.isResistanceTouch(touch(0, RESISTANCE, 95), RESISTANCE, TOLERANCE)).isTrue();
  }

  @Test
  void touch_highAboveResistanceIsValid() {
    assertThat(service.isResistanceTouch(touch(0, 104, 95), RESISTANCE, TOLERANCE)).isTrue();
  }

  @Test
  void touch_highAboveResistanceWithBodyBelowToleranceBoundaryIsValid() {
    assertThat(service.isResistanceTouch(touch(0, 112, 98.5), RESISTANCE, TOLERANCE)).isTrue();
  }

  @Test
  void touch_bodyHighEqualToLowerToleranceBoundaryIsInvalid() {
    assertThat(service.isResistanceTouch(touch(0, 104, 99), RESISTANCE, TOLERANCE)).isFalse();
  }

  @Test
  void touch_bodyHighAboveLowerToleranceBoundaryIsInvalid() {
    assertThat(service.isResistanceTouch(touch(0, 104, 99.5), RESISTANCE, TOLERANCE)).isFalse();
  }

  @Test
  void touch_highBelowResistanceToleranceZoneIsInvalid() {
    assertThat(service.isResistanceTouch(touch(0, 98.9, 95), RESISTANCE, TOLERANCE)).isFalse();
  }

  @Test
  void touches_threeAdjacentTouchesAreValid() {
    List<StockOHLCV> candles = candles(touch(0), touch(1), touch(2));

    assertThat(service.hasResistance(SYMBOL, candles)).isTrue();
    assertThat(service.findResistance(SYMBOL, candles))
        .get()
        .extracting(ResistanceLevel::touchCount)
        .isEqualTo(3);
  }

  @Test
  void touches_threeTouchesWithOneIntermediaryAreValid() {
    List<StockOHLCV> candles = candles(touch(0), filler(1), touch(2), filler(3), touch(4));

    assertThat(service.isResistance(SYMBOL, candles, RESISTANCE)).isTrue();
  }

  @Test
  void touches_threeTouchesWithTwoIntermediariesAreValid() {
    List<StockOHLCV> candles =
        candles(touch(0), filler(1), filler(2), touch(3), filler(4), filler(5), touch(6));

    assertThat(service.hasResistance(SYMBOL, candles)).isTrue();
  }

  @Test
  void touches_twoTouchesWithGapGreaterThanTwoAreValid() {
    List<StockOHLCV> candles = candles(touch(0), filler(1), filler(2), filler(3), touch(4));

    Optional<ResistanceLevel> level = service.findResistance(SYMBOL, candles);

    assertThat(level).isPresent();
    assertThat(level.get().touchCount()).isEqualTo(2);
    assertThat(level.get().price()).isEqualTo(RESISTANCE);
  }

  @Test
  void touches_twoAdjacentTouchesAreInvalid() {
    assertThat(service.hasResistance(SYMBOL, candles(touch(0), touch(1), filler(2)))).isFalse();
  }

  @Test
  void touches_twoTouchesWithGapOfOneAreInvalid() {
    assertThat(service.hasResistance(SYMBOL, candles(touch(0), filler(1), touch(2)))).isFalse();
  }

  @Test
  void touches_twoTouchesWithGapOfTwoAreInvalid() {
    assertThat(service.hasResistance(SYMBOL, candles(touch(0), filler(1), filler(2), touch(3))))
        .isFalse();
  }

  @Test
  void intermediary_allClosesBelowResistanceAreValid() {
    List<StockOHLCV> candles = candles(touch(0), filler(1), filler(2), filler(3), touch(4));

    assertThat(service.hasResistance(SYMBOL, candles)).isTrue();
  }

  @Test
  void intermediary_closeEqualToResistanceIsInvalid() {
    StockOHLCV breakClose = candle(2, 96, 98, 94, RESISTANCE);
    List<StockOHLCV> candles = candles(touch(0), filler(1), breakClose, filler(3), touch(4));

    assertThat(service.hasResistance(SYMBOL, candles)).isFalse();
  }

  @Test
  void intermediary_closeAboveResistanceIsInvalid() {
    StockOHLCV breakClose = candle(2, 96, 102, 94, 101);
    List<StockOHLCV> candles = candles(touch(0), filler(1), breakClose, filler(3), touch(4));

    assertThat(service.hasResistance(SYMBOL, candles)).isFalse();
  }

  @Test
  void intermediary_highAboveResistanceWithCloseBelowResistanceIsValid() {
    // Body reaches the tolerance zone, so this candle is not a touch, but its close stays below R.
    StockOHLCV wickOnly = candle(2, 96, 103, 94, 99.5);
    List<StockOHLCV> candles = candles(touch(0), filler(1), wickOnly, filler(3), touch(4));

    assertThat(service.isResistanceTouch(wickOnly, RESISTANCE, TOLERANCE)).isFalse();
    assertThat(service.isValidIntermediary(wickOnly, RESISTANCE)).isTrue();
    assertThat(service.hasResistance(SYMBOL, candles)).isTrue();
  }

  @Test
  void lookback_ignoresCandlesOutsideTheLastThirtySix() {
    List<StockOHLCV> candles = new ArrayList<>();
    candles.add(touch(0));
    candles.add(touch(1));
    candles.add(touch(2));
    for (int i = 3; i < 39; i++) {
      candles.add(filler(i));
    }

    assertThat(service.hasResistance(SYMBOL, candles)).isFalse();
  }

  @Test
  void history_handlesEmptyAndNullInput() {
    assertThat(service.findResistance(SYMBOL, null)).isEmpty();
    assertThat(service.findAllResistances(SYMBOL, List.of())).isEmpty();
    assertThat(service.hasResistance(SYMBOL, null)).isFalse();
    assertThat(service.isResistance(SYMBOL, List.of(), RESISTANCE)).isFalse();
  }

  @Test
  void history_handlesInsufficientCandleData() {
    assertThat(service.hasResistance(SYMBOL, candles(touch(0), filler(1)))).isFalse();
    assertThat(service.findAllResistances(SYMBOL, candles(touch(0)))).isEmpty();
  }

  @Test
  void history_detectsMultipleValidResistanceLevels() {
    List<StockOHLCV> candles =
        candles(
            touchAt(0, 100),
            filler(1),
            filler(2),
            filler(3),
            touchAt(4, 100),
            filler(5),
            touchAt(6, 130),
            filler(7),
            filler(8),
            filler(9),
            touchAt(10, 130));

    List<ResistanceLevel> levels = service.findAllResistances(SYMBOL, candles);

    assertThat(levels).hasSize(2);
    assertThat(levels).extracting(ResistanceLevel::price).containsExactlyInAnyOrder(100.0, 130.0);
  }

  @Test
  void history_usesLowestQualifyingHighWhenTouchesHaveDifferentHighs() {
    List<StockOHLCV> candles =
        candles(touchAt(0, 102), touchAt(1, 110), touchAt(2, 100), filler(3));

    Optional<ResistanceLevel> level = service.findResistance(SYMBOL, candles);

    assertThat(level).isPresent();
    assertThat(level.get().price()).isEqualTo(100.0);
    assertThat(level.get().touchCount()).isEqualTo(3);
  }

  @Test
  void history_returnsChronologicalTouchDates() {
    List<StockOHLCV> newestFirst = new ArrayList<>(candles(touch(0), touch(1), touch(2)));
    newestFirst.sort((left, right) -> right.getDate().compareTo(left.getDate()));

    ResistanceLevel level = service.findResistance(SYMBOL, newestFirst).orElseThrow();

    assertThat(level.touchDates()).containsExactly(START, START.plusDays(1), START.plusDays(2));
  }

  @Test
  void history_respectsConfigurableTolerance() {
    // Highs sit inside a 1.0 zone below 100, but outside a 0.1 zone.
    List<StockOHLCV> candles =
        candles(touchAt(0, 99.4), touchAt(1, 99.5), touchAt(2, 99.6), filler(3));
    ResistanceService tight =
        new ResistanceService(ResistanceConfig.builder().priceTolerance(0.1).build());
    ResistanceService wide =
        new ResistanceService(ResistanceConfig.builder().priceTolerance(1.0).build());

    assertThat(tight.isResistance(SYMBOL, candles, RESISTANCE)).isFalse();
    assertThat(wide.isResistance(SYMBOL, candles, RESISTANCE)).isTrue();
    assertThat(wide.findResistance(SYMBOL, candles).orElseThrow().price()).isEqualTo(99.4);
    assertThat(wide.findResistance(SYMBOL, candles).orElseThrow().tolerance()).isEqualTo(1.0);
  }

  @Test
  void api_methodsShareTheSameValidationResult() {
    List<StockOHLCV> candles = candles(touch(0), touch(1), touch(2));

    assertThat(service.hasResistance(SYMBOL, candles)).isTrue();
    assertThat(service.findAllResistances(SYMBOL, candles)).hasSize(1);
    assertThat(service.isResistance(SYMBOL, candles, RESISTANCE)).isTrue();
    assertThat(service.findResistance(SYMBOL, candles)).isPresent();
  }

  private static List<StockOHLCV> candles(StockOHLCV... values) {
    return List.of(values);
  }

  private static StockOHLCV touch(int dayOffset) {
    return touch(dayOffset, RESISTANCE, 95);
  }

  private static StockOHLCV touchAt(int dayOffset, double high) {
    return touch(dayOffset, high, 95);
  }

  private static StockOHLCV touch(int dayOffset, double high, double close) {
    return candle(dayOffset, 94, high, 93, close);
  }

  private static StockOHLCV filler(int dayOffset) {
    return candle(dayOffset, 94, 96, 93, 95);
  }

  private static StockOHLCV candle(
      int dayOffset, double open, double high, double low, double close) {
    StockOHLCV ohlcv = new StockOHLCV();
    ohlcv.setSymbol(SYMBOL);
    ohlcv.setDate(START.plusDays(dayOffset));
    ohlcv.setOpen(BigDecimal.valueOf(open));
    ohlcv.setHigh(BigDecimal.valueOf(high));
    ohlcv.setLow(BigDecimal.valueOf(low));
    ohlcv.setClose(BigDecimal.valueOf(close));
    ohlcv.setVolume(1_000L);
    return ohlcv;
  }
}
