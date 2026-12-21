package com.equityseer.entity.trading;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PerformanceMetrics {

  private String experimentId;
  private String experimentName;
  private double initialCapital;
  private double finalEquity;
  private double totalReturn;
  private double cagr;
  private double maxDrawdown;
  private int totalTrades;
  private int winningTrades;
  private int losingTrades;
  private double winRate;
  private double profitFactor;
  private double avgWin;
  private double avgLoss;
  private double expectancy;
  private double sharpeRatio;
  private double avgHoldingPeriod;
  private double portfolioExposure;
}
