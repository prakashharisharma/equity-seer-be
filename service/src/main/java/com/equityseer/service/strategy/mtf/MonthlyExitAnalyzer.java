package com.equityseer.service.strategy.mtf;

import com.equityseer.type.MonthlyExitMethod;
import org.springframework.stereotype.Component;

@Component("mtfMonthlyExitAnalyzer")
public class MonthlyExitAnalyzer {

  public boolean shouldExit(
      TimeframeSnapshot snapshot,
      OpenPosition position,
      MultiTimeframeStrategyConfig config,
      double barLow,
      double barOpen) {
    if (snapshot == null || position == null) {
      return false;
    }
    if (config.isHonorInitialStop() && stopHit(barOpen, barLow, position.getInitialStop())) {
      return true;
    }
    return switch (config.getExitMethod()) {
      case CLOSE_BELOW_EMA20 -> snapshot.close() < snapshot.getEma20();
      case EMA5_CROSS_BELOW_EMA20 -> ema5CrossedBelowEma20(snapshot);
      case ATR_TRAILING_STOP -> trailingStopHit(snapshot, position, config, barLow, barOpen);
    };
  }

  public double resolveExitPrice(
      OpenPosition position,
      TimeframeSnapshot snapshot,
      MultiTimeframeStrategyConfig config,
      double barOpen,
      double barLow) {
    if (config.isHonorInitialStop() && stopHit(barOpen, barLow, position.getInitialStop())) {
      return gapAwareFill(barOpen, position.getInitialStop());
    }
    if (config.getExitMethod() == MonthlyExitMethod.ATR_TRAILING_STOP) {
      double trail = trailingStop(snapshot, position, config);
      if (stopHit(barOpen, barLow, trail)) {
        return gapAwareFill(barOpen, trail);
      }
    }
    return snapshot.close();
  }

  public void markHighestClose(OpenPosition position, double close) {
    if (close > position.getHighestCloseSinceEntry()) {
      position.setHighestCloseSinceEntry(close);
    }
  }

  static boolean ema5CrossedBelowEma20(TimeframeSnapshot s) {
    return s.getPrevEma5() >= s.getPrevEma20() && s.getEma5() < s.getEma20();
  }

  static boolean stopHit(double barOpen, double barLow, double stop) {
    return barLow <= stop;
  }

  static double gapAwareFill(double barOpen, double stop) {
    return barOpen < stop ? barOpen : stop;
  }

  private static boolean trailingStopHit(
      TimeframeSnapshot snapshot,
      OpenPosition position,
      MultiTimeframeStrategyConfig config,
      double barLow,
      double barOpen) {
    return stopHit(barOpen, barLow, trailingStop(snapshot, position, config));
  }

  private static double trailingStop(
      TimeframeSnapshot snapshot, OpenPosition position, MultiTimeframeStrategyConfig config) {
    double highest = Math.max(position.getHighestCloseSinceEntry(), snapshot.close());
    double atr = snapshot.getAtr() > 0 ? snapshot.getAtr() : position.getAtrAtEntry();
    return highest - config.getTrailingStopAtrMultiple() * atr;
  }
}
