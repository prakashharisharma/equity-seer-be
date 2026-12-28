package com.equityseer.service.strategy.mtf;

import org.springframework.stereotype.Component;

@Component("mtfMonthlyFilterEvaluator")
public class MonthlyFilterEvaluator {

  public boolean passes(TimeframeSnapshot monthly, MultiTimeframeStrategyConfig config) {
    if (monthly == null) {
      return false;
    }
    boolean slopeOk = monthly.emaSlopePercent() > config.getMinPositiveSlopePct();
    boolean adxOk = monthly.getAdx() > config.getMonthlyMinAdx();
    return switch (config.getMonthlyFilterMode()) {
      case NONE -> true;
      case EMA_SLOPE -> slopeOk;
      case ADX -> adxOk;
      case EMA_SLOPE_AND_ADX -> slopeOk && adxOk;
    };
  }
}
