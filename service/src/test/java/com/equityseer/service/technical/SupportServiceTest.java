package com.equityseer.service.technical;

import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.SupportLevel;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class SupportServiceTest {

  private static final String SYMBOL = "TCS";
  private static final LocalDate START = LocalDate.of(2024, 1, 1);
  private static final double SUPPORT = 100.0;
  private static final double TOLERANCE = 1.0;

  private final SupportService service = new SupportService();

  @Test
  void touch_requiresLowInSupportZoneAndBodyAboveIt() {
    assertThat(service.isSupportTouch(touch(0), SUPPORT, TOLERANCE)).isTrue();
    assertThat(service.isSupportTouch(filler(1), SUPPORT, TOLERANCE)).isFalse();
  }

  @Test
  void findsSupportWhenPriceRejectedMoreThanTwice() {
    List<StockOHLCV> candles = List.of(touch(0), filler(1), touch(2), filler(3), touch(4));

    List<SupportLevel> levels = service.findAllSupports(SYMBOL, candles);

    assertThat(levels).hasSize(1);
    assertThat(levels.getFirst().price()).isEqualTo(SUPPORT);
    assertThat(levels.getFirst().touchCount()).isEqualTo(3);
    assertThat(service.hasRejectedSupport(SYMBOL, candles, 108)).isTrue();
  }

  @Test
  void rejectsSupportWithOnlyTwoTouches() {
    List<StockOHLCV> candles =
        List.of(touch(0), filler(1, 116), filler(2, 130), filler(3, 144), touch(4));

    assertThat(service.findAllSupports(SYMBOL, candles)).isEmpty();
    assertThat(service.hasRejectedSupport(SYMBOL, candles, 108)).isFalse();
  }

  @Test
  void rejectsSupportWhenCloseIsNotAboveTheLevel() {
    List<StockOHLCV> candles = List.of(touch(0), filler(1), touch(2), filler(3), touch(4));

    assertThat(service.hasRejectedSupport(SYMBOL, candles, 99)).isFalse();
  }

  private static StockOHLCV touch(int dayOffset) {
    return candle(dayOffset, 106, 108, SUPPORT, 105);
  }

  private static StockOHLCV filler(int dayOffset) {
    return filler(dayOffset, 116);
  }

  private static StockOHLCV filler(int dayOffset, double low) {
    return candle(dayOffset, low + 2, low + 6, low, low + 4);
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
