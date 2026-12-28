package com.equityseer.service.strategy.mtf;

import com.equityseer.type.MarketRegime;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class RegimeResult {
  private final MarketRegime regime;
  private final double emaSeparationPercent;
  private final double emaSlopePercent;
  private final double adx;
  private final boolean monthlyBreakout;
  private final double previousHighLookback;
}
