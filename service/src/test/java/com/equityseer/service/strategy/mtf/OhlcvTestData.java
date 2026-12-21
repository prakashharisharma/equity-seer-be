package com.equityseer.service.strategy.mtf;

import com.equityseer.entity.stock.StockOHLCV;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

final class OhlcvTestData {

  private OhlcvTestData() {}

  static StockOHLCV candle(
      String symbol,
      LocalDate date,
      double open,
      double high,
      double low,
      double close,
      long volume) {
    StockOHLCV ohlcv = new StockOHLCV();
    ohlcv.setSymbol(symbol);
    ohlcv.setDate(date);
    ohlcv.setOpen(BigDecimal.valueOf(open));
    ohlcv.setHigh(BigDecimal.valueOf(high));
    ohlcv.setLow(BigDecimal.valueOf(low));
    ohlcv.setClose(BigDecimal.valueOf(close));
    ohlcv.setVolume(volume);
    return ohlcv;
  }

  static TimeframeSnapshot snapshot(
      double prevOpen,
      double prevClose,
      double curOpen,
      double curClose,
      double prevEma5,
      double ema5,
      double prevEma20,
      double ema20) {
    return snapshot(
        "TCS", prevOpen, prevClose, curOpen, curClose, prevEma5, ema5, prevEma20, ema20, 25.0, 5.0);
  }

  static TimeframeSnapshot snapshot(
      double prevOpen,
      double prevClose,
      double curOpen,
      double curClose,
      double prevEma5,
      double ema5,
      double prevEma20,
      double ema20,
      double adx,
      double atr) {
    return snapshot(
        "TCS", prevOpen, prevClose, curOpen, curClose, prevEma5, ema5, prevEma20, ema20, adx, atr);
  }

  static TimeframeSnapshot snapshot(
      String symbol,
      double prevOpen,
      double prevClose,
      double curOpen,
      double curClose,
      double prevEma5,
      double ema5,
      double prevEma20,
      double ema20,
      double adx,
      double atr) {
    LocalDate currentDate = LocalDate.of(2026, 7, 1);
    StockOHLCV previous =
        candle(
            symbol,
            LocalDate.of(2026, 6, 1),
            prevOpen,
            Math.max(prevOpen, prevClose),
            Math.min(prevOpen, prevClose),
            prevClose,
            1_000_000);
    StockOHLCV current =
        candle(
            symbol,
            currentDate,
            curOpen,
            Math.max(curOpen, curClose),
            Math.min(curOpen, curClose),
            curClose,
            1_000_000);
    List<StockOHLCV> newestFirst = new ArrayList<>();
    newestFirst.add(current);
    newestFirst.add(previous);
    return TimeframeSnapshot.builder()
        .current(current)
        .previous(previous)
        .ema5(ema5)
        .prevEma5(prevEma5)
        .ema20(ema20)
        .prevEma20(prevEma20)
        .adx(adx)
        .atr(atr)
        .newestFirst(newestFirst)
        .build();
  }
}
