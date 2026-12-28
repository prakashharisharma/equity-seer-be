package com.equityseer.modal.engine;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Output of one portfolio simulation run. */
public record SimulationResult(
    LocalDate startDate,
    LocalDate endDate,
    BigDecimal initialCapital,
    BigDecimal finalEquity,
    BigDecimal totalCosts,
    List<ClosedTrade> trades,
    List<EquityPoint> equityCurve,
    List<SkippedSignal> skippedSignals) {

  public SimulationResult {
    trades = trades == null ? List.of() : List.copyOf(trades);
    equityCurve = equityCurve == null ? List.of() : List.copyOf(equityCurve);
    skippedSignals = skippedSignals == null ? List.of() : List.copyOf(skippedSignals);
  }
}
