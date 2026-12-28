package com.equityseer.modal.engine;

import com.equityseer.type.engine.EntryStrategy;
import com.equityseer.type.engine.MarketRegime;
import com.equityseer.type.engine.TradeDirection;
import java.time.LocalDate;
import java.util.List;

/**
 * Long entry signal generated at a weekly close. The order is placed for the next session's open;
 * {@code referencePrice} is the signal week's close and the target is re-based on the actual fill.
 *
 * @param weekDate start date of the signal week
 * @param asOf weekly close (Sunday) at which the signal became known
 * @param rewardToRisk (nearest resistance - reference) / risk, or null when no resistance is above
 */
public record TradeSignal(
    String symbol,
    LocalDate weekDate,
    LocalDate asOf,
    EntryStrategy strategy,
    TradeDirection direction,
    double referencePrice,
    StopDecision stop,
    double targetPrice,
    PriceZone triggerZone,
    PriceZone nearestResistance,
    Double rewardToRisk,
    MarketRegime regime,
    SignalScore score,
    List<String> reasons) {

  public TradeSignal {
    reasons = reasons == null ? List.of() : List.copyOf(reasons);
  }
}
