package com.equityseer.config.engine;

import com.equityseer.type.engine.MarketRegime;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class RegimeConfig {

  /** NIFTY 50 proxy for regime and relative strength; the database has no index history. */
  @Builder.Default private String benchmarkSymbol = "NIFTYBEES";

  @Builder.Default private double strongMinEmaSeparationPct = 1.0;
  @Builder.Default private int relativeStrengthLookbackWeeks = 26;

  @Builder.Default private BigDecimal strongBullishMaxAllocation = new BigDecimal("1.00");
  @Builder.Default private BigDecimal weakBullishMaxAllocation = new BigDecimal("0.75");
  @Builder.Default private BigDecimal sidewaysMaxAllocation = new BigDecimal("0.40");
  @Builder.Default private BigDecimal weakBearishMaxAllocation = new BigDecimal("0.20");
  @Builder.Default private BigDecimal strongBearishMaxAllocation = new BigDecimal("0.10");

  public static RegimeConfig defaults() {
    return RegimeConfig.builder().build();
  }

  public BigDecimal maxAllocation(MarketRegime regime) {
    return switch (regime) {
      case STRONG_BULLISH -> strongBullishMaxAllocation;
      case WEAK_BULLISH -> weakBullishMaxAllocation;
      case SIDEWAYS -> sidewaysMaxAllocation;
      case WEAK_BEARISH -> weakBearishMaxAllocation;
      case STRONG_BEARISH -> strongBearishMaxAllocation;
    };
  }
}
