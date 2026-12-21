package com.equityseer.service.strategy.mtf;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class TrendFilterResult {
  private final boolean bullish;
  private final boolean closeAboveEma;
  private final boolean emaAligned;
  private final boolean positiveSlope;
  private final boolean adxConfirmed;
  private final double emaSlopePercent;
  private final double adx;
}
