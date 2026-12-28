package com.equityseer.service.strategy.mtf;

import java.util.List;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class BacktestResult {
  private final String experimentName;
  private final double initialEquity;
  private final double finalEquity;
  private final List<ClosedTrade> trades;
  private final List<EquityPoint> equityCurve;
  private final PerformanceMetrics metrics;
}
