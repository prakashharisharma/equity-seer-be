package com.equityseer.service.trading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.type.StrategyAConfirmationType;
import com.equityseer.type.TimeFrame;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StrategyAAnalyzerTest {

  private static final LocalDate MONTH = LocalDate.of(2026, 2, 1);

  @Test
  void gainCapDependsOnTimeFrame() {
    assertThat(StrategyAAnalyzer.maxGainPct(TimeFrame.DAILY)).isEqualTo(2.0);
    assertThat(StrategyAAnalyzer.maxGainPct(TimeFrame.WEEKLY)).isEqualTo(6.0);
    assertThat(StrategyAAnalyzer.maxGainPct(TimeFrame.MONTHLY)).isEqualTo(18.0);
    assertThat(StrategyAAnalyzer.maxGainPct(TimeFrame.QUARTERLY)).isEqualTo(54.0);
  }

  @Test
  void gainMustStayBelowMonthlyCap() {
    double cap = StrategyAAnalyzer.maxGainPct(TimeFrame.MONTHLY);

    assertThat(StrategyAAnalyzer.gainPct(117.9, 100)).isLessThan(cap);
    assertThat(StrategyAAnalyzer.gainPct(118, 100)).isEqualTo(cap);
    assertThat(StrategyAAnalyzer.gainPct(90, 100)).isEqualTo(-10.0);
  }

  @Test
  void rejectsUnsupportedTimeFrameBeforeFetchingData() {
    StrategyAAnalyzer analyzer = new StrategyAAnalyzer(null, null, null, null);

    assertThatThrownBy(() -> analyzer.evaluate("TCS", MONTH, TimeFrame.YEARLY))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("YEARLY");
    assertThatThrownBy(() -> analyzer.evaluate("TCS", MONTH, null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void currentCandleIsTheOneContainingAsOf() {
    LocalDate asOf = LocalDate.of(2026, 5, 31);

    assertThat(StrategyAAnalyzer.candleStart(asOf, TimeFrame.DAILY)).isEqualTo(asOf);
    assertThat(StrategyAAnalyzer.candleStart(asOf, TimeFrame.WEEKLY))
        .isEqualTo(LocalDate.of(2026, 5, 25));
    assertThat(StrategyAAnalyzer.candleStart(asOf, TimeFrame.MONTHLY))
        .isEqualTo(LocalDate.of(2026, 5, 1));
    assertThat(StrategyAAnalyzer.candleStart(asOf, TimeFrame.QUARTERLY))
        .isEqualTo(LocalDate.of(2026, 4, 1));
    assertThat(StrategyAAnalyzer.candleStart(LocalDate.of(2026, 12, 31), TimeFrame.QUARTERLY))
        .isEqualTo(LocalDate.of(2026, 10, 1));
  }

  @Test
  void greenCloseAboveEma5Confirms() {
    StockOHLCV previous = candle(100, 110, 95, 105);
    StockOHLCV current = candle(100, 108, 94, 106);

    assertThat(StrategyAAnalyzer.confirmation(current, previous, 104))
        .isEqualTo(StrategyAConfirmationType.GREEN_CLOSE_ABOVE_EMA5);
  }

  @Test
  void greenHigherHighHigherLowConfirmsBelowEma5() {
    StockOHLCV previous = candle(100, 110, 95, 105);
    StockOHLCV current = candle(100, 112, 96, 103);

    assertThat(StrategyAAnalyzer.confirmation(current, previous, 104))
        .isEqualTo(StrategyAConfirmationType.GREEN_HIGHER_HIGH_HIGHER_LOW);
  }

  @Test
  void redNeedsHigherHighHigherLowAndEma5Rejection() {
    StockOHLCV previous = candle(100, 110, 95, 105);

    assertThat(StrategyAAnalyzer.confirmation(candle(108, 112, 96, 104), previous, 100))
        .isEqualTo(StrategyAConfirmationType.RED_HIGHER_HIGH_HIGHER_LOW_EMA5_REJECTION);
    assertThat(StrategyAAnalyzer.confirmation(candle(108, 112, 101, 104), previous, 100)).isNull();
    assertThat(StrategyAAnalyzer.confirmation(candle(108, 112, 96, 99), previous, 100)).isNull();
    assertThat(StrategyAAnalyzer.confirmation(candle(108, 109, 96, 104), previous, 100)).isNull();
  }

  @Test
  void volumeMustBeStrictlyAboveSma10() {
    StockOHLCV current = candle(100, 110, 95, 105);
    current.setVolume(1_001L);

    assertThat(StrategyAAnalyzer.volumeAbove(current, Map.of(MONTH, 1_000L))).isTrue();
    assertThat(StrategyAAnalyzer.volumeAbove(current, Map.of(MONTH, 1_001L))).isFalse();
    assertThat(StrategyAAnalyzer.volumeAbove(current, Map.of())).isFalse();
  }

  private static StockOHLCV candle(double open, double high, double low, double close) {
    StockOHLCV ohlcv = new StockOHLCV();
    ohlcv.setSymbol("TCS");
    ohlcv.setDate(MONTH);
    ohlcv.setOpen(BigDecimal.valueOf(open));
    ohlcv.setHigh(BigDecimal.valueOf(high));
    ohlcv.setLow(BigDecimal.valueOf(low));
    ohlcv.setClose(BigDecimal.valueOf(close));
    ohlcv.setVolume(1_000L);
    return ohlcv;
  }
}
