package com.equityseer.modal.engine;

import java.time.LocalDate;
import java.util.List;

/**
 * Outcome of evaluating one stock at a weekly close: the signals found (best first) and, when there
 * are none, the reasons the stock was blocked or each strategy declined.
 */
public record SignalEvaluation(
    String symbol, LocalDate asOf, List<TradeSignal> signals, List<String> reasons) {

  public SignalEvaluation {
    signals = signals == null ? List.of() : List.copyOf(signals);
    reasons = reasons == null ? List.of() : List.copyOf(reasons);
  }

  public boolean hasSignal() {
    return !signals.isEmpty();
  }
}
