package com.equityseer.service.strategy.mtf;

import org.springframework.stereotype.Component;

@Component("mtfRiskManagementService")
public class RiskManagementService {

  public double initialStop(double entryPrice, double atr, MultiTimeframeStrategyConfig config) {
    return entryPrice - config.getInitialStopAtrMultiple() * atr;
  }

  public long quantity(
      double equity,
      double entryPrice,
      double stopLoss,
      MultiTimeframeStrategyConfig config,
      double cash,
      int openPositions) {
    if (openPositions >= config.getMaxHoldings()) {
      return 0L;
    }
    double riskAmount = equity * config.getRiskPerTradePct();
    double stopDistance = entryPrice - stopLoss;
    if (stopDistance <= 0 || entryPrice <= 0) {
      return 0L;
    }
    long qty = (long) Math.floor(riskAmount / stopDistance);
    qty = capByCash(qty, entryPrice, cash);
    qty = capByAllocation(qty, entryPrice, equity, config);
    return qty >= config.getMinQuantity() ? qty : 0L;
  }

  private static long capByCash(long qty, double entryPrice, double cash) {
    long affordable = (long) Math.floor(cash / entryPrice);
    return Math.min(qty, affordable);
  }

  private static long capByAllocation(
      long qty, double entryPrice, double equity, MultiTimeframeStrategyConfig config) {
    double maxNotional = equity * config.getMaxPortfolioAllocationPct();
    long maxQty = (long) Math.floor(maxNotional / entryPrice);
    return Math.min(qty, maxQty);
  }
}
