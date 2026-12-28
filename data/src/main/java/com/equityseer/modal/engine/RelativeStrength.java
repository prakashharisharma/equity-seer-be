package com.equityseer.modal.engine;

import java.time.LocalDate;

/**
 * Stock return relative to the benchmark over the same completed weeks.
 *
 * @param ratio (1 + stock return) / (1 + benchmark return); above 1 means outperformance
 */
public record RelativeStrength(
    String symbol,
    String benchmarkSymbol,
    LocalDate asOf,
    int lookbackWeeks,
    boolean sufficientData,
    double stockReturnPct,
    double benchmarkReturnPct,
    double ratio) {

  public static RelativeStrength insufficient(
      String symbol, String benchmarkSymbol, LocalDate asOf, int lookbackWeeks) {
    return new RelativeStrength(symbol, benchmarkSymbol, asOf, lookbackWeeks, false, 0, 0, 0);
  }

  public boolean outperforming() {
    return sufficientData && ratio > 1.0;
  }
}
