package com.equityseer.service.trading;

import java.util.List;
import java.util.Map;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class StrategyLBacktestResult {
  private final String experiment;
  private final Map<String, String> config;
  private final double initialCapital;
  private final double finalCapital;
  private final double totalReturn;
  private final double cagr;
  private final double maxDrawdown;
  private final double sharpe;
  private final double sortino;
  private final double profitFactor;
  private final double winRate;
  private final int totalTrades;
  private final int winningTrades;
  private final int losingTrades;
  private final double averageWin;
  private final double averageLoss;
  private final double averageHoldingDays;
  private final int maxConsecutiveLosses;
  private final double averageRiskReward;
  private final Map<String, Double> realizedTargets;
  private final Map<String, Double> excursionTargets;
  private final int maxConcurrentPositions;
  private final double averageExposure;
  private final List<StrategyLTrade> trades;
  private final List<double[]> equityCurve;
}
