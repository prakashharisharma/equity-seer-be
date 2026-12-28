package com.equityseer.config.engine;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class EngineConfig {

  @Builder.Default private IndicatorConfig indicators = IndicatorConfig.defaults();
  @Builder.Default private UniverseConfig universe = UniverseConfig.defaults();
  @Builder.Default private SupportResistanceConfig zones = SupportResistanceConfig.defaults();
  @Builder.Default private TrendFilterConfig trend = TrendFilterConfig.defaults();
  @Builder.Default private MonthlySetupConfig monthlySetup = MonthlySetupConfig.defaults();
  @Builder.Default private RegimeConfig regime = RegimeConfig.defaults();
  @Builder.Default private EntryConfig entry = EntryConfig.defaults();
  @Builder.Default private RiskConfig risk = RiskConfig.defaults();
  @Builder.Default private CostConfig costs = CostConfig.defaults();

  /** Years of daily history loaded per symbol so yearly and quarterly indicators can warm up. */
  @Builder.Default private int historyYears = 27;

  public static EngineConfig defaults() {
    return EngineConfig.builder().build();
  }
}
