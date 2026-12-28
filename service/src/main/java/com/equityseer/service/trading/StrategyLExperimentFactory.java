package com.equityseer.service.trading;

import com.equityseer.config.StrategyLConfig;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class StrategyLExperimentFactory {

  public Map<String, StrategyLConfig> experiments() {
    Map<String, StrategyLConfig> experiments = new LinkedHashMap<>();
    experiments.put("E1", originalB());
    experiments.put("E2", originalB().toBuilder().requireSlopeReversal(true).build());
    experiments.put("E3", originalB().toBuilder().requireStrongBullishCandle(true).build());
    experiments.put(
        "E4",
        originalB().toBuilder()
            .requireSlopeReversal(true)
            .requireStrongBullishCandle(true)
            .version("1.0-E4")
            .build());
    experiments.put(
        "E5",
        originalB().toBuilder()
            .requireSlopeReversal(true)
            .requireStrongBullishCandle(true)
            .useAdxFilter(false)
            .version("1.0-E5")
            .build());
    experiments.put(
        "E6",
        originalB().toBuilder()
            .requireSlopeReversal(true)
            .requireStrongBullishCandle(true)
            .monthlyMinEmaSeparation(2.0)
            .version("1.0-E6")
            .build());
    return experiments;
  }

  private static StrategyLConfig originalB() {
    return StrategyLConfig.defaults().toBuilder()
        .requireSlopeReversal(false)
        .requireStrongBullishCandle(false)
        .version("1.0-E1")
        .build();
  }
}
