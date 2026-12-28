package com.equityseer.service.engine;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.IndicatorValues;
import com.equityseer.modal.engine.MultiTimeframeSnapshot;
import com.equityseer.modal.engine.PriceZone;
import com.equityseer.modal.engine.RelativeStrength;
import com.equityseer.modal.engine.TrendAssessment;
import com.equityseer.modal.engine.UniverseCheck;
import com.equityseer.type.TimeFrame;
import com.equityseer.type.engine.SetupStatus;
import com.equityseer.type.engine.TrendDirection;
import com.equityseer.type.engine.ZoneStatus;
import com.equityseer.type.engine.ZoneType;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Candle fixtures shared by the engine tests. */
public final class EngineTestData {

  private EngineTestData() {}

  public static StockOHLCV candle(
      LocalDate date, double open, double high, double low, double close, long volume) {
    StockOHLCV candle = new StockOHLCV();
    candle.setSymbol("TEST");
    candle.setDate(date);
    candle.setOpen(BigDecimal.valueOf(open));
    candle.setHigh(BigDecimal.valueOf(high));
    candle.setLow(BigDecimal.valueOf(low));
    candle.setClose(BigDecimal.valueOf(close));
    candle.setVolume(volume);
    return candle;
  }

  /** Weekly indicator values with volume = volumeRatio x 1000 against a 1000 average. */
  public static IndicatorValues week(
      LocalDate date,
      double open,
      double high,
      double low,
      double close,
      Double ema20,
      Double ema50,
      double atr,
      double rsi,
      double volumeRatio) {
    return new IndicatorValues(
        date,
        open,
        high,
        low,
        close,
        Math.round(volumeRatio * 1000),
        close,
        close,
        ema20,
        ema50,
        null,
        25.0,
        rsi,
        atr,
        1000.0,
        0.0);
  }

  /** Snapshot that passes every gate: eligible, bullish yearly/quarterly, active monthly setup. */
  public static MultiTimeframeSnapshot snapshot(
      IndicatorValues weekly, IndicatorValues previousWeekly, List<PriceZone> zones) {
    LocalDate asOf = weekly.date().plusDays(6);
    return new MultiTimeframeSnapshot(
        "TEST",
        asOf,
        new UniverseCheck("TEST", asOf, true, 1e8, 1e6, weekly.close(), 200, null, List.of()),
        trend(TimeFrame.YEARLY, TrendDirection.BULLISH),
        trend(TimeFrame.QUARTERLY, TrendDirection.BULLISH),
        null,
        SetupStatus.ACTIVE,
        weekly,
        previousWeekly,
        null,
        zones,
        new RelativeStrength("TEST", "NIFTYBEES", asOf, 26, true, 25, 0, 1.25));
  }

  public static TrendAssessment trend(TimeFrame timeFrame, TrendDirection direction) {
    return new TrendAssessment(
        timeFrame, null, true, direction, true, 100, 100.0, 99.0, null, 95.0, null, 30.0, 20,
        List.of());
  }

  public static PriceZone zone(
      ZoneType type, TimeFrame timeFrame, double low, double high, double strength) {
    return new PriceZone(
        type,
        timeFrame,
        low,
        high,
        (low + high) / 2,
        3,
        3,
        strength,
        null,
        null,
        null,
        ZoneStatus.ACTIVE,
        null);
  }

  public static StockOHLCV dateOnly(LocalDate date) {
    return candle(date, 1, 1, 1, 1, 1);
  }

  /**
   * Weekday candles from {@code from} to {@code to} inclusive whose close compounds by {@code
   * dailyGrowth}; each candle opens at the previous close with a 1% range beyond open and close.
   */
  public static List<StockOHLCV> dailyTrend(
      LocalDate from, LocalDate to, double startPrice, double dailyGrowth, long volume) {
    List<StockOHLCV> candles = new ArrayList<>();
    double previous = startPrice;
    for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
      if (date.getDayOfWeek() == DayOfWeek.SATURDAY || date.getDayOfWeek() == DayOfWeek.SUNDAY) {
        continue;
      }
      double close = previous * (1.0 + dailyGrowth);
      candles.add(
          candle(
              date,
              previous,
              Math.max(previous, close) * 1.01,
              Math.min(previous, close) * 0.99,
              close,
              volume));
      previous = close;
    }
    return candles;
  }
}
