package com.equityseer.service.engine.signal;

import static com.equityseer.service.engine.signal.WeeklyCandleMetrics.average;
import static com.equityseer.service.engine.signal.WeeklyCandleMetrics.clamp;
import static com.equityseer.service.engine.signal.WeeklyCandleMetrics.closePosition;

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
 * Weekly close through a resistance zone that the previous weekly close was still below, on strong
 * volume, closing near the high and above EMA20 and EMA50 without being overextended.
 */
@Component
public class BreakoutStrategy implements WeeklyEntryStrategy {

  @Override
  public EntryStrategy type() {
    return EntryStrategy.BREAKOUT;
  }

  @Override
  public boolean enabled(EntryConfig config) {
    return config.isBreakoutEnabled();
  }

  @Override
  public StrategyOutcome evaluate(MultiTimeframeSnapshot snapshot, EngineConfig config) {
    IndicatorValues week = snapshot.weekly();
    IndicatorValues previous = snapshot.previousWeekly();
    Optional<PriceZone> broken =
        snapshot.zones().stream()
            .filter(zone -> zone.type() == ZoneType.RESISTANCE)
            .filter(zone -> brokenThisWeek(zone, week, previous))
            .max(Comparator.comparingDouble(PriceZone::strengthScore));
    if (broken.isEmpty()) {
      return StrategyOutcome.declined(type(), "no resistance zone broken this week");
    }
    PriceZone zone = broken.get();
    EntryConfig entry = config.getEntry();
    double ratio = week.volumeRatio();
    double closePosition = closePosition(week);
    List<String> failures = new ArrayList<>();
    if (ratio < entry.getBreakoutMinVolumeRatio()) {
      failures.add(
          String.format("volume ratio %.2f below %.2f", ratio, entry.getBreakoutMinVolumeRatio()));
    }
    if (closePosition < entry.getBreakoutMinClosePosition()) {
      failures.add(String.format("close at %.0f%% of the weekly range", closePosition * 100));
    }
    double extensionAtr = (week.close() - zone.zoneHigh()) / week.atr();
    if (extensionAtr > entry.getBreakoutMaxExtensionAtr()) {
      failures.add(String.format("close %.1f ATR above the zone", extensionAtr));
    }
    if (week.close() <= week.emaMedium() || week.close() <= week.emaLong()) {
      failures.add("close not above weekly EMA20 and EMA50");
    }
    if (week.rsi() > entry.getBreakoutMaxRsi()) {
      failures.add(String.format("RSI %.1f above %.1f", week.rsi(), entry.getBreakoutMaxRsi()));
    }
    if (!failures.isEmpty()) {
      return StrategyOutcome.declined(type(), failures);
    }
    List<String> reasons = new ArrayList<>();
    reasons.add(
        String.format(
            "closed %.2f above %s resistance %.2f-%.2f (strength %.0f)",
            week.close(), zone.timeFrame(), zone.zoneLow(), zone.zoneHigh(), zone.strengthScore()));
    reasons.add(
        String.format(
            "volume %.2fx average, close at %.0f%% of range", ratio, closePosition * 100));
    double quality =
        average(
            closePosition,
            clamp(ratio / (2 * entry.getBreakoutMinVolumeRatio())),
            zone.strengthScore() / 100.0);
    return StrategyOutcome.triggered(
        new EntryCandidate(type(), zone.zoneLow(), quality, zone, reasons));
  }

  /**
   * Active zone, or a weekly zone invalidated by this very candle, crossed by this week's close.
   */
  static boolean brokenThisWeek(PriceZone zone, IndicatorValues week, IndicatorValues previous) {
    boolean usable = zone.isActive() || week.date().equals(zone.invalidatedDate());
    return usable && previous.close() <= zone.zoneHigh() && week.close() > zone.zoneHigh();
  }
}
