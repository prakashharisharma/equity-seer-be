package com.equityseer.config.engine;

import com.equityseer.type.TimeFrame;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class SupportResistanceConfig {

  @Builder.Default private int weeklyLookback = 104;
  @Builder.Default private int monthlyLookback = 60;
  @Builder.Default private int quarterlyLookback = 40;
  @Builder.Default private int yearlyLookback = 25;

  /** Candles on each side that a swing high/low must exceed. */
  @Builder.Default private int swingStrength = 2;

  @Builder.Default private double tolerancePct = 1.0;
  @Builder.Default private double mergeTolerancePct = 1.0;

  /** Rejection events needed when touches are close together. */
  @Builder.Default private int minRejections = 3;

  /** Two rejection events suffice when more than this many candles separate them. */
  @Builder.Default private int wideSeparationCandles = 2;

  @Builder.Default private double touchWeight = 0.25;
  @Builder.Default private double rejectionWeight = 0.20;
  @Builder.Default private double timeframeWeight = 0.25;
  @Builder.Default private double volumeWeight = 0.15;
  @Builder.Default private double recencyWeight = 0.15;

  @Builder.Default private double yearlyImportance = 1.0;
  @Builder.Default private double quarterlyImportance = 0.8;
  @Builder.Default private double monthlyImportance = 0.6;
  @Builder.Default private double weeklyImportance = 0.4;

  @Builder.Default private int maxScoredRejections = 5;
  @Builder.Default private int reactionCandles = 3;
  @Builder.Default private double fullReactionPct = 5.0;
  @Builder.Default private int volumeLookback = 20;

  public static SupportResistanceConfig defaults() {
    return SupportResistanceConfig.builder().build();
  }

  public int lookback(TimeFrame timeFrame) {
    return switch (timeFrame) {
      case YEARLY -> yearlyLookback;
      case QUARTERLY -> quarterlyLookback;
      case MONTHLY -> monthlyLookback;
      case WEEKLY, DAILY -> weeklyLookback;
    };
  }

  public double importance(TimeFrame timeFrame) {
    return switch (timeFrame) {
      case YEARLY -> yearlyImportance;
      case QUARTERLY -> quarterlyImportance;
      case MONTHLY -> monthlyImportance;
      case WEEKLY, DAILY -> weeklyImportance;
    };
  }
}
