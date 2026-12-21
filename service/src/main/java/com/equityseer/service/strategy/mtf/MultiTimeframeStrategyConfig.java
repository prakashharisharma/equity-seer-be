package com.equityseer.service.strategy.mtf;

import com.equityseer.type.MonthlyEntryStrategy;
import com.equityseer.type.MonthlyExitMethod;
import com.equityseer.type.MonthlyFilterMode;
import java.util.EnumSet;
import java.util.Set;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder(toBuilder = true)
public class MultiTimeframeStrategyConfig {

  @Builder.Default private final int emaFastPeriod = 5;
  @Builder.Default private final int emaMidPeriod = 10;
  @Builder.Default private final int emaSlowPeriod = 20;
  @Builder.Default private final int rsiPeriod = 14;
  @Builder.Default private final int adxPeriod = 14;
  @Builder.Default private final int atrPeriod = 14;
  @Builder.Default private final int volumeSmaPeriod = 20;
  @Builder.Default private final int breakoutLookback = 12;
  @Builder.Default private final int emaSlopeLookback = 1;

  @Builder.Default private final boolean yearlyRequireCloseAboveEma = true;
  @Builder.Default private final boolean yearlyRequireEmaAlignment = true;
  @Builder.Default private final boolean yearlyRequirePositiveSlope = true;
  @Builder.Default private final double yearlyMinAdx = 0.0;

  @Builder.Default private final boolean quarterlyRequireCloseAboveEma = true;
  @Builder.Default private final boolean quarterlyRequireEmaAlignment = true;
  @Builder.Default private final boolean quarterlyRequirePositiveSlope = true;
  @Builder.Default private final double quarterlyMinAdx = 20.0;

  @Builder.Default private final double sidewaysEmaSeparationPct = 1.0;
  @Builder.Default private final double weakTrendEmaSeparationPct = 2.0;
  @Builder.Default private final double adxVeryWeak = 15.0;
  @Builder.Default private final double adxWeak = 20.0;
  @Builder.Default private final double adxDeveloping = 25.0;
  @Builder.Default private final double monthlyMinAdx = 20.0;
  @Builder.Default private final double minPositiveSlopePct = 0.0;

  @Builder.Default private final MonthlyFilterMode monthlyFilterMode = MonthlyFilterMode.NONE;
  @Builder.Default private final boolean useRunningHigherTimeframes = false;

  @Builder.Default
  private final Set<MonthlyEntryStrategy> enabledEntries =
      EnumSet.allOf(MonthlyEntryStrategy.class);

  @Builder.Default private final boolean crossoverRequireGreenCandle = false;
  @Builder.Default private final boolean crossoverRequirePositiveSlope = false;
  @Builder.Default private final boolean reversalRequirePositiveSlope = false;

  @Builder.Default private final MonthlyExitMethod exitMethod = MonthlyExitMethod.CLOSE_BELOW_EMA20;
  @Builder.Default private final double initialStopAtrMultiple = 2.0;
  @Builder.Default private final double trailingStopAtrMultiple = 3.0;
  @Builder.Default private final boolean honorInitialStop = true;

  @Builder.Default private final double riskPerTradePct = 0.01;
  @Builder.Default private final int maxHoldings = 10;
  @Builder.Default private final double maxPortfolioAllocationPct = 1.0;
  @Builder.Default private final long minQuantity = 1L;
  @Builder.Default private final long minAvgVolume = 0L;

  @Builder.Default private final double initialEquity = 1_000_000.0;
  @Builder.Default private final String benchmarkSymbol = "NIFTY500";
  @Builder.Default private final int monthlyFetchCount = 80;
  @Builder.Default private final int quarterlyFetchCount = 80;
  @Builder.Default private final int yearlyFetchCount = 40;
}
