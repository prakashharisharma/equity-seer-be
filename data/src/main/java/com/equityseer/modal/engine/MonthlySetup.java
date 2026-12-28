package com.equityseer.modal.engine;

import com.equityseer.type.engine.TrendDirection;
import java.time.LocalDate;
import java.util.List;

/**
 * Monthly Strategy B Combined evaluation for one completed month. BEARISH setups are reported for
 * market classification only; the engine never trades them.
 *
 * @param direction BULLISH or BEARISH when every condition holds, otherwise SIDEWAYS
 * @param firstActiveWeekEnd first weekly close at which the setup can be used
 * @param expiryWeekEnd last weekly close at which the setup can be used
 */
public record MonthlySetup(
    LocalDate monthDate,
    LocalDate monthEnd,
    TrendDirection direction,
    double open,
    double high,
    double low,
    double close,
    Double emaFast,
    Double previousEmaFast,
    Double previousPreviousEmaFast,
    Double emaMedium,
    double emaSeparationPct,
    double wickToBodyRatio,
    LocalDate firstActiveWeekEnd,
    LocalDate expiryWeekEnd,
    List<String> reasons) {

  public MonthlySetup {
    reasons = reasons == null ? List.of() : List.copyOf(reasons);
  }

  public boolean bullish() {
    return direction == TrendDirection.BULLISH;
  }

  public boolean bearish() {
    return direction == TrendDirection.BEARISH;
  }
}
