package com.equityseer.service.engine.zone;

import com.equityseer.config.engine.SupportResistanceConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.PriceZone;
import com.equityseer.modal.engine.ZoneScore;
import com.equityseer.type.TimeFrame;
import com.equityseer.type.engine.ZoneStatus;
import com.equityseer.type.engine.ZoneType;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Detects support and resistance zones on one timeframe from completed candles only.
 *
 * <p>Resistance: candidate levels come from swing highs and swing body tops. A candle touches the
 * zone when its high reaches {@code level - tolerance} while {@code max(open, close)} stays at or
 * below {@code level + tolerance}; adjacent touching candles form one rejection event. A zone is
 * valid with {@code minRejections} events, or with two events separated by more than {@code
 * wideSeparationCandles} candles. A close above {@code level + tolerance} invalidates a valid zone;
 * before that the count restarts. Support runs the same rules on mirrored prices.
 */
@Service
public class SupportResistanceService {

  private static final Comparator<PriceZone> STRONGEST_FIRST =
      Comparator.comparingDouble(PriceZone::strengthScore).reversed();
  private static final int MIN_VOLUME_HISTORY = 5;

  /** Support and resistance zones for one timeframe, strongest first. */
  public List<PriceZone> findZones(
      List<StockOHLCV> completedNewestFirst, TimeFrame timeFrame, SupportResistanceConfig config) {
    List<PriceZone> zones =
        new ArrayList<>(findZones(completedNewestFirst, timeFrame, ZoneType.SUPPORT, config));
    zones.addAll(findZones(completedNewestFirst, timeFrame, ZoneType.RESISTANCE, config));
    zones.sort(STRONGEST_FIRST);
    return zones;
  }

  public List<PriceZone> findZones(
      List<StockOHLCV> completedNewestFirst,
      TimeFrame timeFrame,
      ZoneType type,
      SupportResistanceConfig config) {
    List<Bar> bars =
        window(completedNewestFirst, config.lookback(timeFrame), type == ZoneType.SUPPORT);
    int strength = Math.max(1, config.getSwingStrength());
    if (bars.size() < 2 * strength + 2) {
      return List.of();
    }
    List<PriceZone> zones = new ArrayList<>();
    for (double level : clusterLevels(candidates(bars, strength), config.getMergeTolerancePct())) {
      evaluate(bars, level, config)
          .ifPresent(draft -> zones.add(toZone(draft, bars, type, timeFrame, config)));
    }
    return merge(zones, config.getMergeTolerancePct());
  }

  /**
   * Merges overlapping zones of the same type and status across timeframes. The higher timeframe
   * zone survives; it inherits the most recent test date of the zones it absorbs.
   */
  public static List<PriceZone> mergeAcrossTimeframes(List<PriceZone> zones, double tolerancePct) {
    List<PriceZone> ordered = new ArrayList<>(zones);
    ordered.sort(
        Comparator.comparing((PriceZone zone) -> zone.status() != ZoneStatus.ACTIVE)
            .thenComparing(zone -> -timeframeRank(zone.timeFrame()))
            .thenComparing(STRONGEST_FIRST));
    List<PriceZone> kept = new ArrayList<>();
    for (PriceZone zone : ordered) {
      int index = overlappingIndex(kept, zone, tolerancePct);
      if (index < 0) {
        kept.add(zone);
        continue;
      }
      PriceZone survivor = kept.get(index);
      if (later(zone.lastTestedDate(), survivor.lastTestedDate())) {
        kept.set(index, survivor.withLastTestedDate(zone.lastTestedDate()));
      }
    }
    kept.sort(STRONGEST_FIRST);
    return kept;
  }

  /** Active support containing or closest below {@code price}. */
  public static Optional<PriceZone> nearestSupportBelow(List<PriceZone> zones, double price) {
    return zones.stream()
        .filter(zone -> zone.type() == ZoneType.SUPPORT && zone.isActive())
        .filter(zone -> zone.zoneLow() <= price)
        .max(Comparator.comparingDouble(PriceZone::zoneHigh));
  }

  /** Active resistance whose zone starts above {@code price}, closest first. */
  public static Optional<PriceZone> nearestResistanceAbove(List<PriceZone> zones, double price) {
    return zones.stream()
        .filter(zone -> zone.type() == ZoneType.RESISTANCE && zone.isActive())
        .filter(zone -> zone.zoneLow() > price)
        .min(Comparator.comparingDouble(PriceZone::zoneLow));
  }

  static boolean isValid(List<Event> events, SupportResistanceConfig config) {
    if (events.size() >= Math.max(2, config.getMinRejections())) {
      return true;
    }
    if (events.size() < 2) {
      return false;
    }
    for (int i = 1; i < events.size(); i++) {
      int gap = events.get(i).start - events.get(i - 1).end - 1;
      if (gap > config.getWideSeparationCandles()) {
        return true;
      }
    }
    return false;
  }

  private Optional<Draft> evaluate(List<Bar> bars, double level, SupportResistanceConfig config) {
    double band = Math.abs(level) * config.getTolerancePct() / 100.0;
    double lower = level - band;
    double upper = level + band;
    List<Event> events = new ArrayList<>();
    int touches = 0;
    int validIndex = -1;
    int invalidIndex = -1;
    for (int i = 0; i < bars.size(); i++) {
      Bar bar = bars.get(i);
      if (!events.isEmpty() && bar.close() > upper) {
        if (validIndex >= 0) {
          invalidIndex = i;
          break;
        }
        events.clear();
        touches = 0;
        continue;
      }
      if (bar.high() < lower || bar.bodyTop() > upper) {
        continue;
      }
      touches++;
      Event last = events.isEmpty() ? null : events.getLast();
      if (last != null && last.end == i - 1) {
        last.extend(i, bar);
      } else {
        events.add(new Event(i, bar));
      }
      if (validIndex < 0 && isValid(events, config)) {
        validIndex = i;
      }
    }
    if (validIndex < 0) {
      return Optional.empty();
    }
    return Optional.of(
        new Draft(level, lower, upper, List.copyOf(events), touches, validIndex, invalidIndex));
  }

  private PriceZone toZone(
      Draft draft,
      List<Bar> bars,
      ZoneType type,
      TimeFrame timeFrame,
      SupportResistanceConfig config) {
    ZoneScore score = score(draft, bars, timeFrame, config);
    boolean mirrored = type == ZoneType.SUPPORT;
    LocalDate invalidated =
        draft.invalidIndex() >= 0 ? bars.get(draft.invalidIndex()).date() : null;
    return new PriceZone(
        type,
        timeFrame,
        mirrored ? -draft.upper() : draft.lower(),
        mirrored ? -draft.lower() : draft.upper(),
        mirrored ? -draft.level() : draft.level(),
        draft.touchCount(),
        draft.events().size(),
        weighted(score, config),
        score,
        bars.get(draft.validIndex()).date(),
        bars.get(draft.events().getLast().end).date(),
        invalidated == null ? ZoneStatus.ACTIVE : ZoneStatus.INVALIDATED,
        invalidated);
  }

  private static ZoneScore score(
      Draft draft, List<Bar> bars, TimeFrame timeFrame, SupportResistanceConfig config) {
    List<Event> events = draft.events();
    int maxScored = Math.max(1, config.getMaxScoredRejections());
    double rejection = 0.0;
    int volumeChecked = 0;
    int volumeConfirmed = 0;
    for (Event event : events) {
      rejection += 0.5 * event.wickRatio + 0.5 * reaction(bars, event, draft.level(), config);
      Double average = averageVolumeBefore(bars, event.start, config.getVolumeLookback());
      if (average != null) {
        volumeChecked++;
        volumeConfirmed += event.maxVolume >= average ? 1 : 0;
      }
    }
    int lookback = Math.max(1, config.lookback(timeFrame));
    int candlesSinceTest = bars.size() - 1 - events.getLast().end;
    return new ZoneScore(
        Math.min(events.size(), maxScored) / (double) maxScored,
        rejection / events.size(),
        config.importance(timeFrame),
        volumeChecked == 0 ? 0.0 : volumeConfirmed / (double) volumeChecked,
        Math.max(0.0, 1.0 - candlesSinceTest / (double) lookback));
  }

  private static double weighted(ZoneScore score, SupportResistanceConfig config) {
    double totalWeight =
        config.getTouchWeight()
            + config.getRejectionWeight()
            + config.getTimeframeWeight()
            + config.getVolumeWeight()
            + config.getRecencyWeight();
    if (totalWeight <= 0) {
      return 0.0;
    }
    double sum =
        config.getTouchWeight() * score.touches()
            + config.getRejectionWeight() * score.rejection()
            + config.getTimeframeWeight() * score.timeframe()
            + config.getVolumeWeight() * score.volume()
            + config.getRecencyWeight() * score.recency();
    return 100.0 * sum / totalWeight;
  }

  /** Move away from the level within the next few candles, as a fraction of a full reaction. */
  private static double reaction(
      List<Bar> bars, Event event, double level, SupportResistanceConfig config) {
    double full = Math.abs(level) * config.getFullReactionPct() / 100.0;
    int end = Math.min(bars.size() - 1, event.end + config.getReactionCandles());
    if (full <= 0 || event.end + 1 > end) {
      return 0.0;
    }
    double lowest = Double.MAX_VALUE;
    for (int i = event.end + 1; i <= end; i++) {
      lowest = Math.min(lowest, bars.get(i).low());
    }
    return clamp((level - lowest) / full);
  }

  private static Double averageVolumeBefore(List<Bar> bars, int index, int lookback) {
    int start = Math.max(0, index - lookback);
    int count = index - start;
    if (count < Math.min(MIN_VOLUME_HISTORY, lookback) || count <= 0) {
      return null;
    }
    double sum = 0.0;
    for (int i = start; i < index; i++) {
      sum += bars.get(i).volume();
    }
    return sum / count;
  }

  private static List<Double> candidates(List<Bar> bars, int strength) {
    List<Double> candidates = new ArrayList<>();
    for (int i = strength; i < bars.size() - strength; i++) {
      boolean swingHigh = true;
      boolean swingBody = true;
      for (int j = i - strength; j <= i + strength; j++) {
        if (j != i) {
          swingHigh &= bars.get(j).high() <= bars.get(i).high();
          swingBody &= bars.get(j).bodyTop() <= bars.get(i).bodyTop();
        }
      }
      if (swingHigh) {
        candidates.add(bars.get(i).high());
      }
      if (swingBody) {
        candidates.add(bars.get(i).bodyTop());
      }
    }
    return candidates;
  }

  /** Groups candidate prices within the merge tolerance and returns each group's median. */
  static List<Double> clusterLevels(List<Double> prices, double tolerancePct) {
    List<Double> sorted = new ArrayList<>(prices);
    sorted.sort(Double::compare);
    List<Double> levels = new ArrayList<>();
    List<Double> group = new ArrayList<>();
    for (double price : sorted) {
      if (!group.isEmpty()
          && price - group.getFirst() > Math.abs(group.getFirst()) * tolerancePct / 100.0) {
        levels.add(median(group));
        group = new ArrayList<>();
      }
      group.add(price);
    }
    if (!group.isEmpty()) {
      levels.add(median(group));
    }
    return levels;
  }

  private static List<PriceZone> merge(List<PriceZone> zones, double tolerancePct) {
    List<PriceZone> ordered = new ArrayList<>(zones);
    ordered.sort(
        Comparator.comparing((PriceZone zone) -> zone.status() != ZoneStatus.ACTIVE)
            .thenComparing(STRONGEST_FIRST));
    List<PriceZone> kept = new ArrayList<>();
    for (PriceZone zone : ordered) {
      int index = overlappingIndex(kept, zone, tolerancePct);
      if (index < 0) {
        kept.add(zone);
      } else {
        PriceZone survivor = kept.get(index);
        kept.set(
            index,
            survivor.withBounds(
                Math.min(survivor.zoneLow(), zone.zoneLow()),
                Math.max(survivor.zoneHigh(), zone.zoneHigh())));
      }
    }
    kept.sort(STRONGEST_FIRST);
    return kept;
  }

  private static int overlappingIndex(List<PriceZone> kept, PriceZone zone, double tolerancePct) {
    for (int i = 0; i < kept.size(); i++) {
      PriceZone other = kept.get(i);
      if (other.type() == zone.type()
          && other.status() == zone.status()
          && overlaps(other, zone, tolerancePct)) {
        return i;
      }
    }
    return -1;
  }

  private static boolean overlaps(PriceZone left, PriceZone right, double tolerancePct) {
    double tolerance = Math.abs(left.midpoint()) * tolerancePct / 100.0;
    return left.zoneLow() <= right.zoneHigh() + tolerance
        && right.zoneLow() <= left.zoneHigh() + tolerance;
  }

  private static int timeframeRank(TimeFrame timeFrame) {
    return switch (timeFrame) {
      case YEARLY -> 4;
      case QUARTERLY -> 3;
      case MONTHLY -> 2;
      case WEEKLY -> 1;
      case DAILY -> 0;
    };
  }

  private static boolean later(LocalDate candidate, LocalDate current) {
    return candidate != null && (current == null || candidate.isAfter(current));
  }

  private static double median(List<Double> sortedGroup) {
    int size = sortedGroup.size();
    return size % 2 == 1
        ? sortedGroup.get(size / 2)
        : (sortedGroup.get(size / 2 - 1) + sortedGroup.get(size / 2)) / 2.0;
  }

  private static double clamp(double value) {
    return Math.max(0.0, Math.min(1.0, value));
  }

  private static List<Bar> window(
      List<StockOHLCV> candlesNewestFirst, int lookback, boolean mirrored) {
    List<Bar> bars = new ArrayList<>();
    if (candlesNewestFirst == null) {
      return bars;
    }
    for (StockOHLCV candle : candlesNewestFirst) {
      if (candle != null && candle.getDate() != null && candle.getClose() != null) {
        Bar bar = Bar.of(candle);
        bars.add(mirrored ? bar.mirrored() : bar);
      }
    }
    bars.sort(Comparator.comparing(Bar::date));
    return bars.size() <= lookback ? bars : bars.subList(bars.size() - lookback, bars.size());
  }

  /** Price bar; support is evaluated as resistance on mirrored (negated, high/low swapped) bars. */
  private record Bar(
      LocalDate date, double open, double high, double low, double close, long volume) {

    static Bar of(StockOHLCV candle) {
      return new Bar(
          candle.getDate(),
          candle.getOpen().doubleValue(),
          candle.getHigh().doubleValue(),
          candle.getLow().doubleValue(),
          candle.getClose().doubleValue(),
          candle.getVolume() == null ? 0L : candle.getVolume());
    }

    Bar mirrored() {
      return new Bar(date, -open, -low, -high, -close, volume);
    }

    double bodyTop() {
      return Math.max(open, close);
    }
  }

  static final class Event {
    final int start;
    int end;
    double wickRatio;
    long maxVolume;

    Event(int index, Bar bar) {
      this.start = index;
      this.end = index;
      this.wickRatio = wickRatio(bar);
      this.maxVolume = bar.volume();
    }

    Event(int start, int end) {
      this.start = start;
      this.end = end;
    }

    void extend(int index, Bar bar) {
      end = index;
      wickRatio = Math.max(wickRatio, wickRatio(bar));
      maxVolume = Math.max(maxVolume, bar.volume());
    }

    private static double wickRatio(Bar bar) {
      double range = bar.high() - bar.low();
      return range <= 0 ? 0.0 : (bar.high() - bar.bodyTop()) / range;
    }
  }

  private record Draft(
      double level,
      double lower,
      double upper,
      List<Event> events,
      int touchCount,
      int validIndex,
      int invalidIndex) {}
}
