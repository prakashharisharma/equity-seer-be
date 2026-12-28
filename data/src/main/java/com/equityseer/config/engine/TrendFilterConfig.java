package com.equityseer.config.engine;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class TrendFilterConfig {

  @Builder.Default private boolean yearlyFilterEnabled = true;

  /** Accept EMA5 &gt; EMA20 OR EMA5 &gt; EMA10 instead of EMA5 &gt; EMA20 alone. */
  @Builder.Default private boolean yearlyAlternativeEmaCondition = false;

  /** Compare against EMA10 when the stock has too few yearly candles for EMA20. */
  @Builder.Default private boolean yearlyFallbackToShortEma = true;

  @Builder.Default private boolean quarterlyFilterEnabled = true;
  @Builder.Default private boolean quarterlyAdxFilterEnabled = true;
  @Builder.Default private double quarterlyAdxThreshold = 20.0;

  /** Treat a filter without enough completed candles as neutral instead of failing it. */
  @Builder.Default private boolean allowInsufficientHistory = true;

  public static TrendFilterConfig defaults() {
    return TrendFilterConfig.builder().build();
  }
}
