package com.equityseer.service.strategy.mtf;

import lombok.experimental.UtilityClass;

@UtilityClass
public class IndicatorMath {

  private static final double HUNDRED = 100.0;

  /**
   * Percentage slope over the configured lookback. Returns 0.0 when the previous EMA is zero or
   * invalid so callers can treat the result as neutral.
   */
  public static double emaSlopePercent(double currentEma, double previousEma) {
    if (!isValid(previousEma) || !isValid(currentEma)) {
      return 0.0;
    }
    return ((currentEma - previousEma) / previousEma) * HUNDRED;
  }

  public static double emaSeparationPercent(double emaFast, double emaSlow, double close) {
    if (!isValid(close)) {
      return 0.0;
    }
    return (Math.abs(emaFast - emaSlow) / close) * HUNDRED;
  }

  public static boolean isValid(double value) {
    return !Double.isNaN(value) && !Double.isInfinite(value) && value != 0.0;
  }
}
