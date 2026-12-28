package com.equityseer.service.engine.indicator;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.IndicatorValues;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Indicator values for one symbol and timeframe, looked up by candle date. */
public final class IndicatorSeries {

  private final Map<LocalDate, IndicatorValues> byDate;

  IndicatorSeries(Map<LocalDate, IndicatorValues> byDate) {
    this.byDate = Map.copyOf(byDate);
  }

  public static IndicatorSeries empty() {
    return new IndicatorSeries(new HashMap<>());
  }

  public static IndicatorSeries of(List<IndicatorValues> values) {
    Map<LocalDate, IndicatorValues> byDate = new HashMap<>();
    for (IndicatorValues value : values) {
      byDate.put(value.date(), value);
    }
    return new IndicatorSeries(byDate);
  }

  /** Values for the candle dated {@code candleDate}, or null if that candle is unknown. */
  public IndicatorValues at(LocalDate candleDate) {
    return candleDate == null ? null : byDate.get(candleDate);
  }

  /** Values for the given candles in the same order; missing candles map to null. */
  public List<IndicatorValues> forCandles(List<StockOHLCV> candles, int maxCount) {
    List<IndicatorValues> values = new ArrayList<>();
    if (candles == null) {
      return values;
    }
    for (int i = 0; i < candles.size() && i < maxCount; i++) {
      values.add(at(candles.get(i).getDate()));
    }
    return values;
  }

  public int size() {
    return byDate.size();
  }
}
