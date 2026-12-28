package com.equityseer.config.engine;

import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Stop placement, position sizing, portfolio limits and exit management. */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class RiskConfig {

  @Builder.Default private BigDecimal riskPerTradePct = new BigDecimal("0.01");
  @Builder.Default private BigDecimal maxAggregateRiskPct = new BigDecimal("0.05");
  @Builder.Default private int maxPositions = 10;
  @Builder.Default private BigDecimal maxPositionPct = new BigDecimal("0.20");

  /** Off until a symbol-to-sector mapping is supplied. */
  @Builder.Default private boolean sectorCapEnabled = false;

  @Builder.Default private BigDecimal maxSectorPct = new BigDecimal("0.25");

  /** Cash held back per share bought to cover brokerage, STT and other charges. */
  @Builder.Default private BigDecimal cashCostBufferPct = new BigDecimal("0.003");

  @Builder.Default private double stopBufferAtr = 0.25;
  @Builder.Default private double minStopAtr = 1.0;
  @Builder.Default private double maxStopAtr = 3.0;
  @Builder.Default private double maxStopPct = 20.0;

  @Builder.Default private double partialBookingR = 2.0;
  @Builder.Default private BigDecimal partialBookingFraction = new BigDecimal("0.5");
  @Builder.Default private boolean breakevenAfterPartial = true;
  @Builder.Default private double trailingAtrMultiple = 3.0;

  /** Skip the entry when the next session opens more than this % above the signal close. */
  @Builder.Default private double maxEntryGapPct = 5.0;

  public static RiskConfig defaults() {
    return RiskConfig.builder().build();
  }
}
