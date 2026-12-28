package com.equityseer.modal.engine;

import java.time.LocalDate;
import java.util.List;

/**
 * What is known at a weekly close: the market regime and the long signals to act on at the next
 * session, best first.
 */
public record WeeklyDecision(LocalDate asOf, RegimeAssessment regime, List<TradeSignal> signals) {

  public WeeklyDecision {
    signals = signals == null ? List.of() : List.copyOf(signals);
  }
}
