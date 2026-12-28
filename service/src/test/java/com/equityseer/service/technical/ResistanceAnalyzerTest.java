package com.equityseer.service.technical;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.ResistanceFilterResult;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.type.TimeFrame;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ResistanceAnalyzerTest {

  private static final LocalDate START = LocalDate.of(2020, 1, 1);
  private final ResistanceAnalyzer analyzer = new ResistanceAnalyzer(null);

  @Test
  void validWhenThreeTouchesHoldLowestHigh() {
    List<StockOHLCV> candles = seeded(touch(2, 99.5), quiet(3), quiet(4));

    ResistanceFilterResult result = analyzer.horizontalResistanceInWindow(candles);

    assertThat(result.valid()).isTrue();
    assertThat(result.resistance()).isEqualTo(99);
    assertThat(result.respectCount()).isEqualTo(3);
    assertThat(result.flipCount()).isZero();
  }

  @Test
  void popAndRejectPairInSeedDoesNotHideLowerHigh() {
    List<StockOHLCV> candles =
        List.of(
            candle(0, 90, 92, 80, 82),
            touch(1, 99),
            quiet(2),
            touch(3, 99.5),
            candle(4, 92, 112, 91, 110),
            candle(5, 111, 112, 88, 90),
            touch(6, 100));

    ResistanceFilterResult result = analyzer.horizontalResistanceInWindow(candles);

    assertThat(result.valid()).isTrue();
    assertThat(result.resistance()).isEqualTo(99.5);
    assertThat(result.respectCount()).isEqualTo(4);
  }

  @Test
  void touchLimitIsResistanceLineMinusOnePointSevenPercent() {
    List<StockOHLCV> within = seeded(touch(2, 97.4), quiet(3), touch(4, 97.4));
    List<StockOHLCV> beyond = seeded(touch(2, 97.2), quiet(3), touch(4, 97.2));

    assertThat(analyzer.horizontalResistanceInWindow(within).respectCount()).isEqualTo(4);
    assertThat(analyzer.horizontalResistanceInWindow(beyond).respectCount()).isEqualTo(2);
    assertThat(analyzer.horizontalResistanceInWindow(beyond).valid()).isFalse();
  }

  @Test
  void onlyHighsAboveHighestBodyOfLastFourSeedTheLine() {
    List<StockOHLCV> candles =
        List.of(
            candle(0, 90, 92, 80, 82),
            touch(1, 99.5),
            quiet(2),
            touch(3, 99.5),
            quiet(4),
            touch(5, 99),
            candle(6, 50, 60, 45, 48));

    ResistanceFilterResult result = analyzer.horizontalResistanceInWindow(candles);

    assertThat(result.resistance()).isEqualTo(99);
    assertThat(result.valid()).isTrue();
  }

  @Test
  void invalidWhenNoHighSitsAboveHighestBodyOfLastFour() {
    List<StockOHLCV> candles =
        List.of(candle(0, 90, 92, 80, 82), quiet(1), quiet(2), quiet(3), quiet(4));

    ResistanceFilterResult result = analyzer.horizontalResistanceInWindow(candles);

    assertThat(result.valid()).isFalse();
    assertThat(result.reason()).isEqualTo("no high above highest body in last 4");
  }

  @Test
  void adjacentTouchesEachCount() {
    List<StockOHLCV> candles = seeded(touch(2, 99.5), touch(3, 99.5), quiet(4));

    ResistanceFilterResult result = analyzer.horizontalResistanceInWindow(candles);

    assertThat(result.valid()).isTrue();
    assertThat(result.respectCount()).isEqualTo(4);
  }

  @Test
  void invalidWithOnlyTwoTouches() {
    ResistanceFilterResult result =
        analyzer.horizontalResistanceInWindow(seeded(quiet(2), quiet(3), quiet(4)));

    assertThat(result.valid()).isFalse();
    assertThat(result.respectCount()).isEqualTo(2);
    assertThat(result.reason()).isEqualTo("respect count below 3");
  }

  @Test
  void validWithTwoTouchesThreeCandlesApart() {
    List<StockOHLCV> candles =
        List.of(
            candle(0, 90, 92, 80, 82), touch(1, 100), quiet(2), quiet(3), quiet(4), touch(5, 99.5));

    ResistanceFilterResult result = analyzer.horizontalResistanceInWindow(candles);

    assertThat(result.valid()).isTrue();
    assertThat(result.resistance()).isEqualTo(99.5);
    assertThat(result.respectCount()).isEqualTo(2);
  }

  @Test
  void invalidWithTwoTouchesOnlyTwoCandlesApart() {
    List<StockOHLCV> candles =
        List.of(candle(0, 90, 92, 80, 82), touch(1, 100), quiet(2), quiet(3), touch(4, 99.5));

    ResistanceFilterResult result = analyzer.horizontalResistanceInWindow(candles);

    assertThat(result.valid()).isFalse();
    assertThat(result.respectCount()).isEqualTo(2);
  }

  @Test
  void greenCloseAboveThenRedCloseBelowCountsAsRejection() {
    List<StockOHLCV> candles =
        seeded(candle(2, 96, 103, 95, 102), candle(3, 97, 97.2, 90, 92), quiet(4));

    ResistanceFilterResult result = analyzer.horizontalResistanceInWindow(candles);

    assertThat(result.valid()).isTrue();
    assertThat(result.respectCount()).isEqualTo(3);
  }

  @Test
  void breakdownAfterGreenCandleThatOpenedAboveLineIsNotATouch() {
    List<StockOHLCV> candles =
        seeded(candle(2, 100, 103, 99.5, 102), candle(3, 102, 102.5, 94, 96), quiet(4));

    ResistanceFilterResult result = analyzer.horizontalResistanceInWindow(candles);

    assertThat(result.valid()).isFalse();
    assertThat(result.respectCount()).isEqualTo(2);
  }

  @Test
  void touchesBeforeLastBreakDoNotCount() {
    List<StockOHLCV> candles =
        List.of(
            candle(0, 90, 92, 80, 82),
            touch(1, 99.5),
            candle(2, 103, 104, 98, 101),
            candle(3, 101, 102, 88, 90),
            quiet(4),
            quiet(5),
            touch(6, 99),
            quiet(7),
            touch(8, 100));

    ResistanceFilterResult result = analyzer.horizontalResistanceInWindow(candles);

    assertThat(result.valid()).isFalse();
    assertThat(result.resistance()).isEqualTo(99);
    assertThat(result.respectCount()).isEqualTo(2);
  }

  @Test
  void resistanceBrokenEarlierIsRescoredFromLaterRejection() {
    List<StockOHLCV> candles =
        List.of(
            candle(0, 90, 92, 80, 82),
            candle(1, 112, 113, 100, 108),
            candle(2, 108, 109, 88, 90),
            touch(3, 99.5),
            quiet(4),
            touch(5, 99),
            quiet(6),
            touch(7, 100));

    ResistanceFilterResult result = analyzer.horizontalResistanceInWindow(candles);

    assertThat(result.valid()).isTrue();
    assertThat(result.resistance()).isEqualTo(99);
    assertThat(result.respectCount()).isEqualTo(3);
    assertThat(result.flipCount()).isZero();
  }

  @Test
  void flipCountIsTouchCountOfSupportBeforeBreakdown() {
    List<StockOHLCV> candles =
        List.of(
            candle(0, 104, 106, 100, 105),
            candle(1, 104, 106, 104, 105),
            candle(2, 104, 106, 99.5, 105),
            candle(3, 104, 106, 104, 105),
            candle(4, 104, 106, 99.8, 105),
            candle(5, 104, 105, 88, 90),
            touch(6, 99.5),
            quiet(7),
            touch(8, 99),
            quiet(9),
            touch(10, 100));

    ResistanceFilterResult result = analyzer.horizontalResistanceInWindow(candles);

    assertThat(result.valid()).isTrue();
    assertThat(result.resistance()).isEqualTo(99);
    assertThat(result.respectCount()).isEqualTo(3);
    assertThat(result.flipCount()).isEqualTo(3);
  }

  @Test
  void ignoresCandlesBeforeFirstCloseBelowLine() {
    List<StockOHLCV> candles =
        List.of(
            candle(0, 100, 105, 99.5, 104),
            candle(1, 95, 103, 94, 102),
            candle(2, 96, 97, 88, 90),
            touch(3, 99.5),
            quiet(4),
            touch(5, 99),
            quiet(6),
            touch(7, 100));

    ResistanceFilterResult result = analyzer.horizontalResistanceInWindow(candles);

    assertThat(result.valid()).isTrue();
    assertThat(result.respectCount()).isEqualTo(3);
  }

  @Test
  void ignoresTouchesOlderThanTwentyCandles() {
    List<StockOHLCV> candles = new ArrayList<>();
    candles.add(quiet(0));
    candles.add(touch(1, 99.5));
    for (int i = 2; i < 19; i++) {
      candles.add(quiet(i));
    }
    candles.add(touch(19, 99));
    candles.add(quiet(20));
    candles.add(touch(21, 100));

    ResistanceFilterResult result = analyzer.horizontalResistanceInWindow(candles);

    assertThat(result.valid()).isFalse();
    assertThat(result.respectCount()).isEqualTo(2);
  }

  @Test
  void stepsBackToEarlierWindowWhenLatestHasNoResistance() {
    List<StockOHLCV> candles = new ArrayList<>(seeded(touch(2, 99.5), quiet(3), quiet(4)));
    for (int i = 9; i <= 12; i++) {
      candles.add(quiet(i));
    }

    ResistanceFilterResult result = analyzer.horizontalResistance(candles);

    assertThat(analyzer.horizontalResistanceInWindow(candles).valid()).isFalse();
    assertThat(result.valid()).isTrue();
    assertThat(result.resistance()).isEqualTo(100);
    assertThat(result.respectCount()).isEqualTo(3);
  }

  @Test
  void steppedBackResistanceCountsTouchesAfterItsWindow() {
    List<StockOHLCV> candles =
        List.of(
            candle(0, 90, 92, 80, 82),
            candle(1, 94, 100, 90, 95),
            quiet(2),
            quiet(3),
            quiet(4),
            candle(5, 94, 110, 90, 95),
            quiet(6),
            candle(7, 94, 106, 90, 95),
            quiet(8),
            quiet(9),
            quiet(10),
            quiet(11));

    ResistanceFilterResult result = analyzer.horizontalResistance(candles);

    assertThat(analyzer.horizontalResistanceInWindow(candles).valid()).isFalse();
    assertThat(result.valid()).isTrue();
    assertThat(result.resistance()).isEqualTo(100);
    assertThat(result.respectCount()).isEqualTo(3);
  }

  @Test
  void skipsEarlierResistanceBrokenByLaterCandles() {
    List<StockOHLCV> candles = new ArrayList<>(seeded(touch(2, 99.5), quiet(3), quiet(4)));
    candles.add(quiet(9));
    candles.add(quiet(10));
    candles.add(candle(11, 105, 106, 101, 103));
    candles.add(quiet(12));

    ResistanceFilterResult result = analyzer.horizontalResistance(candles);

    assertThat(result.valid()).isFalse();
  }

  @Test
  void horizontalResistanceBySymbolReadsCompletedCandlesOfTimeFrame() {
    StockOHLCVService ohlcv = mock(StockOHLCVService.class);
    when(ohlcv.getAdjusted("TCS", TimeFrame.WEEKLY, 41, LocalDate.of(2026, 11, 15)))
        .thenReturn(seeded(touch(2, 99.5), quiet(3), quiet(4)));

    ResistanceFilterResult result =
        new ResistanceAnalyzer(ohlcv)
            .horizontalResistance("TCS", TimeFrame.WEEKLY, LocalDate.of(2026, 11, 18));

    assertThat(result.valid()).isTrue();
    assertThat(result.resistance()).isEqualTo(99);
  }

  /**
   * Candle 0 leads in below the line, candles 2-4 are the given candles, and candles 5-8 seed a
   * line of 99 (highs 99 and 100 above the highest body 94) with two touches of their own.
   */
  private static List<StockOHLCV> seeded(StockOHLCV c2, StockOHLCV c3, StockOHLCV c4) {
    return List.of(
        candle(0, 90, 92, 80, 82),
        quiet(1),
        c2,
        c3,
        c4,
        quiet(5),
        touch(6, 99),
        quiet(7),
        touch(8, 100));
  }

  private static StockOHLCV touch(int offset, double high) {
    return candle(offset, 94, high, 90, 92);
  }

  private static StockOHLCV quiet(int offset) {
    return candle(offset, 84, 84, 80, 82);
  }

  private static StockOHLCV candle(int offset, double open, double high, double low, double close) {
    StockOHLCV ohlcv = new StockOHLCV();
    ohlcv.setSymbol("TCS");
    ohlcv.setDate(START.plusDays(offset));
    ohlcv.setOpen(BigDecimal.valueOf(open));
    ohlcv.setHigh(BigDecimal.valueOf(high));
    ohlcv.setLow(BigDecimal.valueOf(low));
    ohlcv.setClose(BigDecimal.valueOf(close));
    ohlcv.setVolume(1_000L);
    return ohlcv;
  }
}
