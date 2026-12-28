package com.equityseer.service.engine.signal;

import com.equityseer.modal.engine.IndicatorValues;
import lombok.experimental.UtilityClass;

/** Shape measurements of a single candle, each as a fraction of its high-low range. */
@UtilityClass
public class WeeklyCandleMetrics {

  /** 0 when the close is at the low, 1 at the high; 0.5 for a zero-range candle. */
  public static double closePosition(IndicatorValues candle) {
    double range = candle.high() - candle.low();
    return range <= 0 ? 0.5 : (candle.close() - candle.low()) / range;
  }

  public static double lowerWickRatio(IndicatorValues candle) {
    double range = candle.high() - candle.low();
    return range <= 0 ? 0.0 : (Math.min(candle.open(), candle.close()) - candle.low()) / range;
  }

  public static double clamp(double value) {
    return Math.max(0.0, Math.min(1.0, value));
  }

  public static double average(double... values) {
    double sum = 0.0;
    for (double value : values) {
      sum += value;
    }
    return values.length == 0 ? 0.0 : sum / values.length;
  }
}
