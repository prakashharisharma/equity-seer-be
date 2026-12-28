package com.equityseer.config.engine;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class MonthlySetupConfig {

  @Builder.Default private double minEmaSeparationPct = 1.0;
  @Builder.Default private double maxWickToBodyRatio = 0.20;
  @Builder.Default private int expiryWeeks = 4;

  /** A weekly close below the setup month's low ends a bullish setup early. */
  @Builder.Default private boolean invalidateOnSetupLowBreak = true;

  public static MonthlySetupConfig defaults() {
    return MonthlySetupConfig.builder().build();
  }
}
