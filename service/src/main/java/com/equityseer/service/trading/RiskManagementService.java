package com.equityseer.service.trading;

import com.equityseer.config.MultiTimeframeStrategyConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class RiskManagementService {

  /**
   * Calculate position size based on risk per trade.
   *
   * @param portfolioEquity Total portfolio equity
   * @param entryPrice Entry price
   * @param stopLoss Stop loss price
   * @param config Strategy configuration
   * @return Calculated position size (quantity)
   */
  public int calculatePositionSize(
      double portfolioEquity,
      double entryPrice,
      double stopLoss,
      MultiTimeframeStrategyConfig config) {

    if (entryPrice <= 0 || stopLoss <= 0 || stopLoss >= entryPrice) {
      log.warn("Invalid prices for position sizing: entry={}, stopLoss={}", entryPrice, stopLoss);
      return 0;
    }

    double riskAmount = portfolioEquity * (config.getRiskPerTradePercentage() / 100.0);
    double riskPerShare = entryPrice - stopLoss;

    if (riskPerShare <= 0) {
      log.warn("Risk per share must be positive: {}", riskPerShare);
      return 0;
    }

    double positionSize = riskAmount / riskPerShare;

    // Round down to integer
    return (int) Math.floor(positionSize);
  }

  /**
   * Calculate position value.
   *
   * @param quantity Number of shares
   * @param entryPrice Entry price
   * @return Total position value
   */
  public double calculatePositionValue(int quantity, double entryPrice) {
    return quantity * entryPrice;
  }

  /**
   * Calculate position value as percentage of portfolio.
   *
   * @param positionValue Total position value
   * @param portfolioEquity Total portfolio equity
   * @return Position allocation percentage
   */
  public double calculatePositionAllocationPercentage(
      double positionValue, double portfolioEquity) {
    if (portfolioEquity <= 0) {
      return 0.0;
    }
    return (positionValue / portfolioEquity) * 100.0;
  }

  /**
   * Check if position allocation exceeds maximum allowed.
   *
   * @param positionValue Total position value
   * @param portfolioEquity Total portfolio equity
   * @param maxAllocationPercentage Maximum allowed allocation percentage
   * @return true if allocation exceeds maximum
   */
  public boolean exceedsMaxAllocation(
      double positionValue, double portfolioEquity, double maxAllocationPercentage) {
    double allocationPercentage =
        calculatePositionAllocationPercentage(positionValue, portfolioEquity);
    return allocationPercentage > maxAllocationPercentage;
  }

  /**
   * Calculate initial stop loss.
   *
   * @param entryPrice Entry price
   * @param atr ATR value
   * @param config Strategy configuration
   * @return Stop loss price
   */
  public double calculateStopLoss(
      double entryPrice, double atr, MultiTimeframeStrategyConfig config) {
    return entryPrice - (atr * config.getAtrStopLossMultiplier());
  }

  /**
   * Calculate trailing stop.
   *
   * @param highestCloseSinceEntry Highest close since entry
   * @param atr ATR value
   * @param config Strategy configuration
   * @return Trailing stop price
   */
  public double calculateTrailingStop(
      double highestCloseSinceEntry, double atr, MultiTimeframeStrategyConfig config) {
    return highestCloseSinceEntry - (atr * config.getAtrTrailingStopMultiplier());
  }

  /**
   * Calculate risk-reward ratio.
   *
   * @param entryPrice Entry price
   * @param stopLoss Stop loss price
   * @param target Target price
   * @return Risk-reward ratio
   */
  public double calculateRiskRewardRatio(double entryPrice, double stopLoss, double target) {
    double risk = entryPrice - stopLoss;
    double reward = target - entryPrice;

    if (risk <= 0) {
      return 0.0;
    }

    return reward / risk;
  }

  /**
   * Calculate potential loss amount.
   *
   * @param quantity Number of shares
   * @param entryPrice Entry price
   * @param stopLoss Stop loss price
   * @return Potential loss amount
   */
  public double calculatePotentialLoss(int quantity, double entryPrice, double stopLoss) {
    return quantity * (entryPrice - stopLoss);
  }

  /**
   * Calculate potential profit amount.
   *
   * @param quantity Number of shares
   * @param entryPrice Entry price
   * @param target Target price
   * @return Potential profit amount
   */
  public double calculatePotentialProfit(int quantity, double entryPrice, double target) {
    return quantity * (target - entryPrice);
  }
}
