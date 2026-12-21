package com.equityseer.config;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MultiTimeframeStrategyConfig {

  // Indicator periods
  @Builder.Default private int ema5Period = 5;
  @Builder.Default private int ema10Period = 10;
  @Builder.Default private int ema20Period = 20;
  @Builder.Default private int ema50Period = 50;
  @Builder.Default private int sma100Period = 100;
  @Builder.Default private int sma200Period = 200;
  @Builder.Default private int rsiPeriod = 14;
  @Builder.Default private int adxPeriod = 14;
  @Builder.Default private int atrPeriod = 14;
  @Builder.Default private int volumeSmaPeriod = 20;
  @Builder.Default private int breakoutLookback = 12;
  @Builder.Default private int monthlyFetchCount = 220;

  // Yearly trend filter
  @Builder.Default private boolean useYearlyTrendFilter = true;
  @Builder.Default private boolean yearlyRequireCloseAboveEma5 = true;
  @Builder.Default private boolean yearlyRequireEma5AboveEma20 = true;
  @Builder.Default private boolean yearlyRequirePositiveSlope = true;
  @Builder.Default private double yearlyEmaSlopeThreshold = 0.0;

  // Quarterly trend filter
  @Builder.Default private boolean useQuarterlyTrendFilter = true;
  @Builder.Default private boolean quarterlyRequireCloseAboveEma5 = true;
  @Builder.Default private boolean quarterlyRequireEma5AboveEma20 = true;
  @Builder.Default private boolean quarterlyRequirePositiveSlope = true;
  @Builder.Default private boolean quarterlyRequireAdx = true;
  @Builder.Default private double quarterlyEmaSlopeThreshold = 0.0;
  @Builder.Default private double quarterlyAdxThreshold = 20.0;

  // Monthly regime analyzer thresholds
  @Builder.Default private double emaSeparationSidewaysThreshold = 1.0;
  @Builder.Default private double emaSeparationWeakTrendThreshold = 2.0;
  @Builder.Default private double monthlyAdxVeryWeakThreshold = 15.0;
  @Builder.Default private double monthlyAdxWeakThreshold = 20.0;
  @Builder.Default private double monthlyAdxDevelopingThreshold = 25.0;
  @Builder.Default private int emaSlopeLookback = 1;

  // Monthly entry strategy confirmations
  @Builder.Default private boolean requireGreenCandleForCrossover = false;
  @Builder.Default private boolean requireEmaSlopePositiveForCrossover = false;
  @Builder.Default private boolean requireEmaSlopePositiveForReversal = false;
  @Builder.Default private boolean requireEmaSlopePositiveForContinuation = false;

  // Monthly filter configurations
  @Builder.Default private boolean useMonthlyEmaSlopeFilter = false;
  @Builder.Default private boolean useMonthlyAdxFilter = false;
  @Builder.Default private double monthlyEmaSlopeFilterThreshold = 0.0;
  @Builder.Default private double monthlyAdxFilterThreshold = 20.0;

  // Risk management
  @Builder.Default private double riskPerTradePercentage = 1.0;
  @Builder.Default private int maxSimultaneousHoldings = 10;
  @Builder.Default private double atrStopLossMultiplier = 2.0;
  @Builder.Default private double atrTrailingStopMultiplier = 3.0;

  // Exit strategies
  @Builder.Default private boolean useExitA = true; // Monthly close < EMA 20
  @Builder.Default private boolean useExitB = false; // EMA 5 crosses below EMA 20
  @Builder.Default private boolean useExitC = false; // ATR trailing stop

  // Timeframe behavior
  @Builder.Default private boolean useRunningHigherTimeframes = false;
}
