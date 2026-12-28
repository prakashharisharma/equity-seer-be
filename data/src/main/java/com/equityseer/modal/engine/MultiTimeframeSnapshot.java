package com.equityseer.modal.engine;

import com.equityseer.type.engine.SetupStatus;
import java.time.LocalDate;
import java.util.List;

/**
 * Everything the weekly entry rules need for one stock at one weekly close, built only from candles
 * completed on or before {@code asOf}.
 *
 * @param monthlySetup most recent bullish monthly setup in its usable window, or null
 * @param zones support and resistance zones from all four timeframes, strongest first
 */
public record MultiTimeframeSnapshot(
    String symbol,
    LocalDate asOf,
    UniverseCheck universe,
    TrendAssessment yearly,
    TrendAssessment quarterly,
    MonthlySetup monthlySetup,
    SetupStatus setupStatus,
    IndicatorValues weekly,
    IndicatorValues previousWeekly,
    IndicatorValues monthly,
    List<PriceZone> zones,
    RelativeStrength relativeStrength) {

  public MultiTimeframeSnapshot {
    zones = zones == null ? List.of() : List.copyOf(zones);
  }
}
