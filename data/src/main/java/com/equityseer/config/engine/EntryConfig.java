package com.equityseer.config.engine;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Weekly entry rules for the three long strategies and the signal score weights. */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class EntryConfig {

  @Builder.Default private boolean breakoutEnabled = true;
  @Builder.Default private boolean emaPullbackEnabled = true;
  @Builder.Default private boolean supportReversalEnabled = true;

  @Builder.Default private boolean requireMonthlySetup = true;
  @Builder.Default private boolean requireRelativeStrength = false;

  /** Minimum (nearest resistance - entry) / risk when a resistance zone lies above the entry. */
  @Builder.Default private double minRewardToRisk = 1.5;

  @Builder.Default private double breakoutMinVolumeRatio = 1.5;
  @Builder.Default private double breakoutMinClosePosition = 0.6;
  @Builder.Default private double breakoutMaxExtensionAtr = 1.5;
  @Builder.Default private double breakoutMaxRsi = 80.0;

  @Builder.Default private double pullbackTouchTolerancePct = 1.0;
  @Builder.Default private double pullbackMinClosePosition = 0.5;
  @Builder.Default private double pullbackMinVolumeRatio = 0.8;
  @Builder.Default private double pullbackMinRsi = 40.0;
  @Builder.Default private double pullbackMaxRsi = 70.0;

  @Builder.Default private double reversalMinVolumeRatio = 1.2;
  @Builder.Default private double reversalMinLowerWickRatio = 0.4;
  @Builder.Default private double reversalMaxRsi = 65.0;

  @Builder.Default private double trendWeight = 25.0;
  @Builder.Default private double setupWeight = 25.0;
  @Builder.Default private double volumeWeight = 15.0;
  @Builder.Default private double relativeStrengthWeight = 15.0;
  @Builder.Default private double regimeWeight = 10.0;
  @Builder.Default private double rewardRiskWeight = 10.0;

  public static EntryConfig defaults() {
    return EntryConfig.builder().build();
  }
}
