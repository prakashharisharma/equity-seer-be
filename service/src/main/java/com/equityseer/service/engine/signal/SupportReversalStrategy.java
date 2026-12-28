package com.equityseer.service.engine.signal;

import static com.equityseer.service.engine.signal.WeeklyCandleMetrics.average;
import static com.equityseer.service.engine.signal.WeeklyCandleMetrics.clamp;
import static com.equityseer.service.engine.signal.WeeklyCandleMetrics.closePosition;
import static com.equityseer.service.engine.signal.WeeklyCandleMetrics.lowerWickRatio;

import com.equityseer.config.engine.EngineConfig;
import com.equityseer.config.engine.EntryConfig;
import com.equityseer.modal.engine.IndicatorValues;
import com.equityseer.modal.engine.MultiTimeframeSnapshot;
import com.equityseer.modal.engine.PriceZone;
import com.equityseer.type.engine.EntryStrategy;
import com.equityseer.type.engine.ZoneType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Rejection of an active support zone: the weekly low trades into the zone and a green candle
 * closes above its midpoint with a long lower wick or above the previous week's high.
 */
@Component
public class SupportReversalStrategy implements WeeklyEntryStrategy {

  private static final double FULL_LOWER_WICK = 0.6;

  @Override
  public EntryStrategy type() {
    return EntryStrategy.SUPPORT_REVERSAL;
  }

  @Override
  public boolean enabled(EntryConfig config) {
    return config.isSupportReversalEnabled();
  }

  @Override
  public StrategyOutcome evaluate(MultiTimeframeSnapshot snapshot, EngineConfig config) {
    IndicatorValues week = snapshot.weekly();
    IndicatorValues previous = snapshot.previousWeekly();
    Optional<PriceZone> tested =
        snapshot.zones().stream()
            .filter(zone -> zone.type() == ZoneType.SUPPORT && zone.isActive())
            .filter(zone -> week.low() <= zone.zoneHigh() && week.close() > zone.midpoint())
            .max(Comparator.comparingDouble(PriceZone::strengthScore));
    if (tested.isEmpty()) {
      return StrategyOutcome.declined(type(), "no active support tested and held this week");
    }
    PriceZone zone = tested.get();
    EntryConfig entry = config.getEntry();
    double lowerWick = lowerWickRatio(week);
    boolean engulfs = week.close() > previous.high();
    List<String> failures = new ArrayList<>();
    if (!week.bullishCandle()) {
      failures.add("weekly candle not green");
    }
    if (lowerWick < entry.getReversalMinLowerWickRatio() && !engulfs) {
      failures.add(
          String.format(
              "lower wick %.0f%% of range and close not above previous high", lowerWick * 100));
    }
    if (week.volumeRatio() < entry.getReversalMinVolumeRatio()) {
      failures.add(
          String.format(
              "volume ratio %.2f below %.2f",
              week.volumeRatio(), entry.getReversalMinVolumeRatio()));
    }
    if (week.rsi() > entry.getReversalMaxRsi()) {
      failures.add(String.format("RSI %.1f above %.1f", week.rsi(), entry.getReversalMaxRsi()));
    }
    if (!failures.isEmpty()) {
      return StrategyOutcome.declined(type(), failures);
    }
    List<String> reasons = new ArrayList<>();
    reasons.add(
        String.format(
            "low %.2f tested %s support %.2f-%.2f (strength %.0f), closed %.2f",
            week.low(),
            zone.timeFrame(),
            zone.zoneLow(),
            zone.zoneHigh(),
            zone.strengthScore(),
            week.close()));
    reasons.add(
        String.format(
            "lower wick %.0f%% of range%s, volume %.2fx average",
            lowerWick * 100, engulfs ? ", closed above previous high" : "", week.volumeRatio()));
    double quality =
        average(
            zone.strengthScore() / 100.0, clamp(lowerWick / FULL_LOWER_WICK), closePosition(week));
    return StrategyOutcome.triggered(
        new EntryCandidate(type(), Math.min(zone.zoneLow(), week.low()), quality, zone, reasons));
  }
}
