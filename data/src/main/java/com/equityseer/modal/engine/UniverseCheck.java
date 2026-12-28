package com.equityseer.modal.engine;

import java.time.LocalDate;
import java.util.List;

/** Liquidity, price, history and data-quality eligibility of one stock as of a date. */
public record UniverseCheck(
    String symbol,
    LocalDate asOf,
    boolean eligible,
    double avgDailyTradedValue,
    double avgWeeklyVolume,
    double lastClose,
    int historyWeeks,
    LocalDate suspectedCorporateActionDate,
    List<String> reasons) {

  public UniverseCheck {
    reasons = reasons == null ? List.of() : List.copyOf(reasons);
  }
}
