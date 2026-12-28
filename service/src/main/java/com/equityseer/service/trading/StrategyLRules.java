package com.equityseer.service.trading;

import com.equityseer.config.StrategyLConfig;

final class StrategyLRules {

  private StrategyLRules() {}

  static boolean yearlyFilter(
      double close, double emaFast, double emaSlow, double previousEmaFast) {
    return close > emaFast && emaFast > emaSlow && emaFast > previousEmaFast;
  }

  static boolean quarterlyFilter(
      double close,
      double emaFast,
      double emaMid,
      double emaSlow,
      double previousEmaFast,
      double adx,
      StrategyLConfig config) {
    boolean aligned = emaFast > emaSlow || emaFast > emaMid;
    boolean trend = close > emaFast && aligned && emaFast > previousEmaFast;
    if (!trend) {
      return false;
    }
    return !config.isUseAdxFilter() || adx > config.getQuarterlyAdxThreshold();
  }

  static double separation(double emaFast, double emaSlow, double close) {
    if (close == 0.0) {
      return 0.0;
    }
    return Math.abs(emaFast - emaSlow) / close * 100.0;
  }

  static boolean separationPassed(double separation, StrategyLConfig config) {
    return separation >= config.getMonthlyMinEmaSeparation();
  }

  static double slope(double currentEma, double previousEma) {
    if (previousEma == 0.0) {
      return 0.0;
    }
    return (currentEma - previousEma) / previousEma * 100.0;
  }

  static boolean originalStrategyB(
      double prevClose, double prevOpen, double close, double open, double emaFast) {
    return prevClose < prevOpen && close > open && close > emaFast;
  }

  static boolean slopeReversal(double currentEma, double previousEma, double emaTwoAgo) {
    return slope(previousEma, emaTwoAgo) < 0.0 && slope(currentEma, previousEma) > 0.0;
  }

  static boolean strongBullishCandle(
      double open, double high, double close, StrategyLConfig config) {
    double body = close - open;
    double upperWick = high - Math.max(open, close);
    return body > 0.0
        && upperWick >= 0.0
        && upperWick < body * config.getMonthlyMaxUpperWickRatio();
  }

  static boolean monthlySignal(
      double prevClose,
      double prevOpen,
      double open,
      double high,
      double close,
      double emaFast,
      double previousEmaFast,
      double emaTwoAgo,
      StrategyLConfig config) {
    if (!originalStrategyB(prevClose, prevOpen, close, open, emaFast)) {
      return false;
    }
    if (config.isRequireSlopeReversal() && !slopeReversal(emaFast, previousEmaFast, emaTwoAgo)) {
      return false;
    }
    return !config.isRequireStrongBullishCandle() || strongBullishCandle(open, high, close, config);
  }

  static boolean weeklyEntry(double close, double previousHigh, double emaFast) {
    return close > previousHigh && close > emaFast;
  }

  static double initialStop(double entryPrice, double atr, StrategyLConfig config) {
    return entryPrice - config.getInitialStopAtrMultiplier() * atr;
  }

  static double trailingStop(double highestWeeklyClose, double atr, StrategyLConfig config) {
    return highestWeeklyClose - config.getTrailingStopAtrMultiplier() * atr;
  }

  static double effectiveStop(double previousStop, double trailingStop) {
    return Math.max(previousStop, trailingStop);
  }

  static Double stopFill(double open, double low, double stop) {
    if (open < stop) {
      return open;
    }
    if (low <= stop) {
      return stop;
    }
    return null;
  }

  static double buyPrice(double open, StrategyLConfig config) {
    return open * (1.0 + config.getSlippageRate());
  }

  static double sellPrice(double price, StrategyLConfig config) {
    return price * (1.0 - config.getSlippageRate());
  }

  static double sideCost(double notional, boolean buy, StrategyLConfig config) {
    double brokerage = notional * config.getBrokerageRate();
    double exchange = notional * config.getExchangeRate();
    double sebi = notional * config.getSebiRate();
    double gst = (brokerage + exchange + sebi) * config.getGstRate();
    double stt = buy ? 0.0 : notional * config.getSttRate();
    double stamp = buy ? notional * config.getStampDutyRate() : 0.0;
    return brokerage + exchange + sebi + gst + stt + stamp;
  }

  static int quantity(
      double equity,
      double cash,
      double exposure,
      double entry,
      double stop,
      StrategyLConfig config) {
    if (stop >= entry || entry <= 0.0 || equity <= 0.0) {
      return 0;
    }
    double riskAmount = equity * config.getRiskPercentage();
    int qty = (int) Math.floor(riskAmount / (entry - stop));
    qty = Math.min(qty, (int) Math.floor(cash / entry));
    qty = Math.min(qty, (int) Math.floor(equity * config.getMaxAllocationPerStockPct() / entry));
    double remaining = equity * config.getMaxAggregateExposurePct() - exposure;
    if (remaining <= 0.0) {
      return 0;
    }
    qty = Math.min(qty, (int) Math.floor(remaining / entry));
    return Math.max(qty, 0);
  }
}
