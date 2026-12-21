package com.equityseer.service.strategy.mtf;

import org.springframework.stereotype.Component;

@Component("mtfYearlyTrendAnalyzer")
public class YearlyTrendAnalyzer {

  public TrendFilterResult analyze(
      TimeframeSnapshot snapshot, MultiTimeframeStrategyConfig config) {
    if (snapshot == null) {
      return TrendFilterResult.builder().bullish(false).build();
    }
    boolean closeAboveEma = snapshot.close() > snapshot.getEma5();
    boolean emaAligned = snapshot.getEma5() > snapshot.getEma20();
    double slope = snapshot.emaSlopePercent();
    boolean positiveSlope = slope > config.getMinPositiveSlopePct();
    boolean adxConfirmed = snapshot.getAdx() > config.getYearlyMinAdx();
    boolean bullish =
        passes(config.isYearlyRequireCloseAboveEma(), closeAboveEma)
            && passes(config.isYearlyRequireEmaAlignment(), emaAligned)
            && passes(config.isYearlyRequirePositiveSlope(), positiveSlope)
            && (config.getYearlyMinAdx() <= 0 || adxConfirmed);
    return TrendFilterResult.builder()
        .bullish(bullish)
        .closeAboveEma(closeAboveEma)
        .emaAligned(emaAligned)
        .positiveSlope(positiveSlope)
        .adxConfirmed(adxConfirmed)
        .emaSlopePercent(slope)
        .adx(snapshot.getAdx())
        .build();
  }

  private static boolean passes(boolean required, boolean condition) {
    return !required || condition;
  }
}
