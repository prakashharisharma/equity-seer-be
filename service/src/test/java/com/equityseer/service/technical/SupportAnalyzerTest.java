package com.equityseer.service.technical;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.SupportFilterResult;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.type.MovingAverage;
import com.equityseer.type.TimeFrame;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SupportAnalyzerTest {

  private static final LocalDate START = LocalDate.of(2020, 1, 1);
  private final SupportAnalyzer analyzer = new SupportAnalyzer(null, null);

  @Test
  void validWhenThreeSeparateTouchesHoldHighestWickLow() {
    List<StockOHLCV> candles =
        List.of(
            candle(0, 90, 95, 88, 92),
            candle(1, 110, 120, 108, 118),
            candle(2, 106, 110, 100.5, 105),
            noWick(3),
            candle(4, 106, 110, 101.5, 105),
            noWick(5),
            candle(6, 106, 110, 101, 108),
            noWick(7),
            candle(8, 106, 110, 100, 108));

    SupportFilterResult result = analyzer.horizontalSupportInWindow(candles);

    assertThat(result.valid()).isTrue();
    assertThat(result.support()).isEqualTo(101);
    assertThat(result.respectCount()).isEqualTo(4);
  }

  @Test
  void dipAndRecoverPairInSeedDoesNotHideHigherLow() {
    List<StockOHLCV> candles =
        List.of(
            candle(0, 110, 120, 108, 118),
            candle(1, 106, 110, 101, 108),
            noWick(2),
            candle(3, 106, 110, 100.5, 108),
            candle(4, 108, 109, 88, 90),
            candle(5, 89, 112, 88, 110),
            candle(6, 106, 110, 101, 108));

    SupportFilterResult result = analyzer.horizontalSupportInWindow(candles);

    assertThat(result.valid()).isTrue();
    assertThat(result.support()).isEqualTo(101);
    assertThat(result.respectCount()).isEqualTo(4);
  }

  @Test
  void touchLimitIsSupportLinePlusOnePointSevenPercent() {
    List<StockOHLCV> within =
        seeded(candle(2, 106, 110, 102.7, 105), noWick(3), candle(4, 106, 110, 102.7, 105));
    List<StockOHLCV> beyond =
        seeded(candle(2, 106, 110, 102.8, 105), noWick(3), candle(4, 106, 110, 102.8, 105));

    assertThat(analyzer.horizontalSupportInWindow(within).respectCount()).isEqualTo(4);
    assertThat(analyzer.horizontalSupportInWindow(beyond).respectCount()).isEqualTo(2);
    assertThat(analyzer.horizontalSupportInWindow(beyond).valid()).isFalse();
  }

  @Test
  void onlyLowsBelowLowestBodyOfLastFourSeedTheLine() {
    List<StockOHLCV> candles =
        List.of(
            candle(0, 110, 120, 108, 118),
            candle(1, 106, 110, 100.5, 108),
            noWick(2),
            candle(3, 106, 110, 100.5, 108),
            noWick(4),
            candle(5, 106, 110, 101, 108),
            candle(6, 200, 210, 150, 205));

    SupportFilterResult result = analyzer.horizontalSupportInWindow(candles);

    assertThat(result.support()).isEqualTo(101);
    assertThat(result.valid()).isTrue();
  }

  @Test
  void invalidWhenNoLowSitsBelowLowestBodyOfLastFour() {
    List<StockOHLCV> candles =
        List.of(candle(0, 110, 120, 108, 118), noWick(1), noWick(2), noWick(3), noWick(4));

    SupportFilterResult result = analyzer.horizontalSupportInWindow(candles);

    assertThat(result.valid()).isFalse();
    assertThat(result.reason()).isEqualTo("no low below lowest body in last 4");
  }

  @Test
  void adjacentTouchesEachCount() {
    List<StockOHLCV> candles =
        seeded(candle(2, 106, 110, 100.5, 105), candle(3, 106, 110, 100.5, 105), noWick(4));

    SupportFilterResult result = analyzer.horizontalSupportInWindow(candles);

    assertThat(result.valid()).isTrue();
    assertThat(result.respectCount()).isEqualTo(4);
    assertThat(result.flipCount()).isZero();
  }

  @Test
  void invalidWithOnlyTwoTouches() {
    List<StockOHLCV> candles = seeded(noWick(2), noWick(3), noWick(4));

    SupportFilterResult result = analyzer.horizontalSupportInWindow(candles);

    assertThat(result.valid()).isFalse();
    assertThat(result.respectCount()).isEqualTo(2);
    assertThat(result.reason()).isEqualTo("respect count below 3");
  }

  @Test
  void validWithTwoTouchesThreeCandlesApart() {
    List<StockOHLCV> candles =
        List.of(
            candle(0, 110, 120, 108, 118),
            candle(1, 106, 110, 100, 108),
            noWick(2),
            noWick(3),
            noWick(4),
            candle(5, 106, 110, 100.5, 108));

    SupportFilterResult result = analyzer.horizontalSupportInWindow(candles);

    assertThat(result.valid()).isTrue();
    assertThat(result.support()).isEqualTo(100.5);
    assertThat(result.respectCount()).isEqualTo(2);
  }

  @Test
  void invalidWithTwoTouchesOnlyTwoCandlesApart() {
    List<StockOHLCV> candles =
        List.of(
            candle(0, 110, 120, 108, 118),
            candle(1, 106, 110, 100, 108),
            noWick(2),
            noWick(3),
            candle(4, 106, 110, 100.5, 108));

    SupportFilterResult result = analyzer.horizontalSupportInWindow(candles);

    assertThat(result.valid()).isFalse();
    assertThat(result.respectCount()).isEqualTo(2);
  }

  @Test
  void redCloseBelowThenGreenCloseAboveCountsAsReclaim() {
    List<StockOHLCV> candles =
        seeded(candle(2, 104, 105, 97, 98), candle(3, 102, 106, 103, 104), noWick(4));

    SupportFilterResult result = analyzer.horizontalSupportInWindow(candles);

    assertThat(result.valid()).isTrue();
    assertThat(result.respectCount()).isEqualTo(3);
  }

  @Test
  void breakoutAfterRedCandleThatOpenedBelowLineIsNotATouch() {
    List<StockOHLCV> candles =
        seeded(candle(2, 100, 100.5, 97, 98), candle(3, 98, 106, 97.5, 104), noWick(4));

    SupportFilterResult result = analyzer.horizontalSupportInWindow(candles);

    assertThat(result.valid()).isFalse();
    assertThat(result.respectCount()).isEqualTo(2);
  }

  @Test
  void touchesBeforeLastBreakDoNotCount() {
    List<StockOHLCV> candles =
        List.of(
            candle(0, 110, 120, 108, 118),
            candle(1, 106, 110, 100.5, 105),
            candle(2, 97, 100, 96, 99),
            candle(3, 99, 112, 98, 110),
            noWick(4),
            noWick(5),
            candle(6, 106, 110, 101, 108),
            noWick(7),
            candle(8, 106, 110, 100, 108));

    SupportFilterResult result = analyzer.horizontalSupportInWindow(candles);

    assertThat(result.valid()).isFalse();
    assertThat(result.support()).isEqualTo(101);
    assertThat(result.respectCount()).isEqualTo(2);
  }

  @Test
  void supportBrokenEarlierIsRescoredFromLaterRecovery() {
    List<StockOHLCV> candles =
        List.of(
            candle(0, 110, 120, 108, 118),
            candle(1, 90, 100, 89, 92),
            candle(2, 92, 112, 91, 110),
            candle(3, 106, 110, 100.5, 105),
            noWick(4),
            candle(5, 106, 110, 101, 108),
            noWick(6),
            candle(7, 106, 110, 100, 108));

    SupportFilterResult result = analyzer.horizontalSupportInWindow(candles);

    assertThat(result.valid()).isTrue();
    assertThat(result.support()).isEqualTo(101);
    assertThat(result.respectCount()).isEqualTo(3);
    assertThat(result.flipCount()).isZero();
  }

  @Test
  void flipCountIsTouchCountOfResistanceBeforeBreakout() {
    List<StockOHLCV> candles =
        List.of(
            candle(0, 96, 100, 94, 95),
            candle(1, 95, 96, 94, 96),
            candle(2, 96, 100.5, 94, 95),
            candle(3, 95, 96, 94, 96),
            candle(4, 96, 100.2, 94, 95),
            candle(5, 96, 112, 95, 110),
            candle(6, 106, 110, 100.5, 105),
            noWick(7),
            candle(8, 106, 110, 101, 108),
            noWick(9),
            candle(10, 106, 110, 100, 108));

    SupportFilterResult result = analyzer.horizontalSupportInWindow(candles);

    assertThat(result.valid()).isTrue();
    assertThat(result.support()).isEqualTo(101);
    assertThat(result.respectCount()).isEqualTo(3);
    assertThat(result.flipCount()).isEqualTo(3);
  }

  @Test
  void ignoresCandlesBeforeFirstCloseAboveLine() {
    List<StockOHLCV> candles =
        List.of(
            candle(0, 80, 85, 78, 84),
            candle(1, 84, 99, 83, 98),
            candle(2, 104, 112, 103, 110),
            candle(3, 106, 110, 100.5, 105),
            noWick(4),
            candle(5, 106, 110, 101, 108),
            noWick(6),
            candle(7, 106, 110, 100, 108));

    SupportFilterResult result = analyzer.horizontalSupportInWindow(candles);

    assertThat(result.valid()).isTrue();
    assertThat(result.respectCount()).isEqualTo(3);
  }

  @Test
  void ignoresTouchesOlderThanTwentyQuarters() {
    List<StockOHLCV> candles = new ArrayList<>();
    candles.add(noWick(0));
    candles.add(candle(1, 106, 110, 100.5, 105));
    for (int i = 2; i < 19; i++) {
      candles.add(noWick(i));
    }
    candles.add(candle(19, 106, 110, 101, 108));
    candles.add(noWick(20));
    candles.add(candle(21, 106, 110, 100, 108));

    SupportFilterResult result = analyzer.horizontalSupportInWindow(candles);

    assertThat(result.valid()).isFalse();
    assertThat(result.respectCount()).isEqualTo(2);
  }

  @Test
  void movingLineUsesLineValueOnEachCandle() {
    List<StockOHLCV> candles =
        List.of(
            touch(0, 90),
            filler(1),
            touch(2, 95),
            filler(3),
            candle(4, 106, 108, 101, 105),
            candle(5, 105, 109, 100, 107));
    Map<LocalDate, Double> line = new HashMap<>();
    double[] values = {90, 92, 95, 97, 100, 101};
    for (int i = 0; i < values.length; i++) {
      line.put(START.plusDays(i), values[i]);
    }

    SupportFilterResult result = analyzer.maSupport(candles, line);

    assertThat(result.valid()).isTrue();
    assertThat(result.support()).isEqualTo(101);
    assertThat(result.respectCount()).isGreaterThanOrEqualTo(3);
  }

  @Test
  void movingLineRejectsLatestBodyBelowLine() {
    List<StockOHLCV> candles =
        List.of(
            touch(0, 90),
            filler(1),
            touch(2, 95),
            candle(3, 106, 108, 101, 105),
            candle(4, 98, 109, 96, 97));
    Map<LocalDate, Double> line = new HashMap<>();
    for (int i = 0; i < 5; i++) {
      line.put(START.plusDays(i), 90.0 + i * 2.5);
    }

    SupportFilterResult result = analyzer.maSupport(candles, line);

    assertThat(result.valid()).isFalse();
    assertThat(result.reason()).isEqualTo("candle body sits below support");
  }

  @Test
  void movingLineNeedsValuesOnLatestTwoCandles() {
    List<StockOHLCV> candles = List.of(touch(0, 100), filler(1), touch(2, 100));

    SupportFilterResult result = analyzer.maSupport(candles, Map.of(START, 100.0));

    assertThat(result.valid()).isFalse();
    assertThat(result.reason()).isEqualTo("line missing on latest candles");
  }

  @Test
  void stepsBackToEarlierWindowWhenLatestHasNoSupport() {
    List<StockOHLCV> candles =
        new ArrayList<>(seeded(candle(2, 106, 110, 100.5, 105), noWick(3), noWick(4)));
    for (int i = 9; i <= 12; i++) {
      candles.add(noWick(i));
    }

    SupportFilterResult result = analyzer.horizontalSupport(candles);

    assertThat(analyzer.horizontalSupportInWindow(candles).valid()).isFalse();
    assertThat(result.valid()).isTrue();
    assertThat(result.support()).isEqualTo(100);
    assertThat(result.respectCount()).isEqualTo(3);
  }

  @Test
  void steppedBackSupportCountsTouchesAfterItsWindow() {
    List<StockOHLCV> candles =
        List.of(
            candle(0, 110, 120, 108, 118),
            candle(1, 106, 110, 100, 105),
            noWick(2),
            noWick(3),
            noWick(4),
            candle(5, 106, 110, 90, 105),
            noWick(6),
            candle(7, 106, 110, 94, 105),
            noWick(8),
            noWick(9),
            noWick(10),
            noWick(11));

    SupportFilterResult result = analyzer.horizontalSupport(candles);

    assertThat(analyzer.horizontalSupportInWindow(candles).valid()).isFalse();
    assertThat(result.valid()).isTrue();
    assertThat(result.support()).isEqualTo(100);
    assertThat(result.respectCount()).isEqualTo(3);
  }

  @Test
  void skipsEarlierSupportBrokenByLaterCandles() {
    List<StockOHLCV> candles =
        new ArrayList<>(seeded(candle(2, 106, 110, 100.5, 105), noWick(3), noWick(4)));
    candles.add(noWick(9));
    candles.add(noWick(10));
    candles.add(candle(11, 95, 99, 94, 97));
    candles.add(noWick(12));

    SupportFilterResult result = analyzer.horizontalSupport(candles);

    assertThat(result.valid()).isFalse();
  }

  @Test
  void horizontalSupportBySymbolReadsCompletedQuarters() {
    StockOHLCVService ohlcv = mock(StockOHLCVService.class);
    LocalDate quarterEnd = LocalDate.of(2026, 9, 30);
    when(ohlcv.getAdjusted("TCS", TimeFrame.QUARTERLY, 41, quarterEnd))
        .thenReturn(seeded(noWick(2), noWick(3), candle(4, 106, 110, 100.5, 105)));

    SupportFilterResult result =
        new SupportAnalyzer(ohlcv, null)
            .horizontalSupport("TCS", TimeFrame.QUARTERLY, LocalDate.of(2026, 11, 15));

    assertThat(result.valid()).isTrue();
    assertThat(result.support()).isEqualTo(101);
  }

  @Test
  void horizontalSupportBySymbolReadsCompletedWeeks() {
    StockOHLCVService ohlcv = mock(StockOHLCVService.class);
    LocalDate lastSunday = LocalDate.of(2026, 11, 15);
    when(ohlcv.getAdjusted("TCS", TimeFrame.WEEKLY, 41, lastSunday))
        .thenReturn(seeded(noWick(2), noWick(3), candle(4, 106, 110, 100.5, 105)));

    SupportFilterResult result =
        new SupportAnalyzer(ohlcv, null)
            .horizontalSupport("TCS", TimeFrame.WEEKLY, LocalDate.of(2026, 11, 18));

    assertThat(result.valid()).isTrue();
    assertThat(result.support()).isEqualTo(101);
  }

  @Test
  void maSupportUsesEmaOrSmaForTheMovingAverage() {
    TechnicalAnalysisService technical = mock(TechnicalAnalysisService.class);
    SupportAnalyzer withTechnical = new SupportAnalyzer(null, technical);
    List<StockOHLCV> candles = List.of(touch(0, 100), filler(1));

    withTechnical.maSupport("TCS", candles, MovingAverage.EMA50);
    withTechnical.maSupport("TCS", candles, MovingAverage.SMA200);

    verify(technical).calculateEMA("TCS", candles, 50);
    verify(technical).calculatePriceSMA("TCS", candles, 200);
  }

  /**
   * Quarters 0-1 lead in above the line, quarters 2-4 are the given candles, and quarters 5-8 seed
   * a line of 101 (wick lows 101 and 100) with two isolated touches of their own.
   */
  private static List<StockOHLCV> seeded(StockOHLCV q2, StockOHLCV q3, StockOHLCV q4) {
    return List.of(
        candle(0, 110, 120, 108, 118),
        noWick(1),
        q2,
        q3,
        q4,
        noWick(5),
        candle(6, 106, 110, 101, 108),
        noWick(7),
        candle(8, 106, 110, 100, 108));
  }

  private static StockOHLCV noWick(int offset) {
    return candle(offset, 116, 120, 116, 118);
  }

  private static StockOHLCV touch(int offset, double support) {
    return candle(offset, support + 6, support + 8, support, support + 5);
  }

  private static StockOHLCV filler(int offset) {
    return candle(offset, 116, 120, 114, 118);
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
