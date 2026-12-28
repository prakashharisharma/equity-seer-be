package com.equityseer.service.strategy.mtf;

import java.util.Map;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class PerformanceMetrics {
  private final double cagr;
  private final double totalReturn;
  private final double maxDrawdown;
  private final double winRate;
  private final double profitFactor;
  private final double averageWinningTrade;
  private final double averageLosingTrade;
  private final double expectancy;
  private final double sharpeRatio;
  private final double averageHoldingPeriodMonths;
  private final int totalTrades;
  private final double averagePortfolioExposure;
  private final Map<String, Double> strategyPnl;
  private final double benchmarkTotalReturn;
  private final double benchmarkCagr;
}
