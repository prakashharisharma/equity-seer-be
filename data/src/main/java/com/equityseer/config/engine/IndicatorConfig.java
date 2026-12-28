package com.equityseer.config.engine;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class IndicatorConfig {

  @Builder.Default private int fastEmaPeriod = 5;
  @Builder.Default private int shortEmaPeriod = 10;
  @Builder.Default private int mediumEmaPeriod = 20;
  @Builder.Default private int longEmaPeriod = 50;
  @Builder.Default private int trendEmaPeriod = 200;
  @Builder.Default private int adxPeriod = 14;
  @Builder.Default private int rsiPeriod = 14;
  @Builder.Default private int atrPeriod = 14;
  @Builder.Default private int volumeSmaPeriod = 20;

  @Builder.Default private double adxStrongThreshold = 25.0;
  @Builder.Default private double adxDevelopingThreshold = 20.0;
  @Builder.Default private double adxWeakThreshold = 18.0;
  @Builder.Default private double rsiBullishThreshold = 50.0;
  @Builder.Default private double volumeStrongRatio = 1.5;
  @Builder.Default private double volumeAcceptableRatio = 1.2;
  @Builder.Default private double volumeWeakRatio = 0.8;

  public static IndicatorConfig defaults() {
    return IndicatorConfig.builder().build();
  }
}
