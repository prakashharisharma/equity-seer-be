package com.equityseer.config.engine;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class UniverseConfig {

  @Builder.Default private int universeSize = 500;
  @Builder.Default private int turnoverRankingLookbackMonths = 6;
  @Builder.Default private int rebalanceEveryMonths = 3;

  @Builder.Default private double minAvgDailyTradedValue = 50_000_000.0;
  @Builder.Default private int tradedValueLookbackSessions = 50;
  @Builder.Default private long minAvgWeeklyVolume = 250_000L;
  @Builder.Default private int weeklyVolumeLookbackWeeks = 10;
  @Builder.Default private double minPrice = 20.0;
  @Builder.Default private int minHistoryWeeks = 104;

  /** Daily OHLCV has no bid/ask data, so the spread limit is only enforced when a source exists. */
  @Builder.Default private boolean spreadFilterEnabled = false;

  @Builder.Default private double maxSpreadPct = 0.5;

  @Builder.Default private double suspectedActionMaxOvernightRatio = 0.60;
  @Builder.Default private double suspectedActionMinOvernightRatio = 1.80;
  @Builder.Default private int corporateActionExclusionWeeks = 104;

  public static UniverseConfig defaults() {
    return UniverseConfig.builder().build();
  }
}
