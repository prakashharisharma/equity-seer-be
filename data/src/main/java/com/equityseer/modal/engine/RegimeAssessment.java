package com.equityseer.modal.engine;

import com.equityseer.type.engine.MarketRegime;
import com.equityseer.type.engine.TrendDirection;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Broad-market regime from the benchmark's completed yearly, quarterly and monthly candles.
 *
 * @param alignmentScore sum of +1 (bullish), -1 (bearish) or 0 per timeframe, in [-3, 3]
 */
public record RegimeAssessment(
    String benchmarkSymbol,
    LocalDate asOf,
    MarketRegime regime,
    BigDecimal maxInvestedAllocation,
    TrendDirection yearly,
    TrendDirection quarterly,
    TrendDirection monthly,
    int alignmentScore,
    Double quarterlyAdx,
    double monthlyEmaSeparationPct,
    List<String> reasons) {

  public RegimeAssessment {
    reasons = reasons == null ? List.of() : List.copyOf(reasons);
  }
}
