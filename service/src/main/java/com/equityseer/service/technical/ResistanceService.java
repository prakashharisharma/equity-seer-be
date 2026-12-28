package com.equityseer.service.technical;

import com.equityseer.config.ResistanceConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.ResistanceLevel;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Detects horizontal resistance from OHLCV candles.
 *
 * <p>Time complexity is O(n^2) for a lookback of n candles: each of up to n candidate highs scans
 * the window a constant number of times while the resistance reference stabilizes. Extra space is
 * O(n) for the working window, touch indexes, and detected levels.
 */
@Slf4j
@Service
public class ResistanceService {

  static final int DEFAULT_LOOKBACK_PERIOD = 36;
  static final double DEFAULT_PRICE_TOLERANCE = 1.0;

  private static final int MIN_TOUCHES_FOR_CLOSE_GAPS = 3;
  private static final int WIDE_SEPARATION_GAP = 2;

  private final int lookbackPeriod;
  private final double priceTolerance;

  public ResistanceService() {
    this(ResistanceConfig.builder().build());
  }

  public ResistanceService(ResistanceConfig config) {
    ResistanceConfig effective = config == null ? ResistanceConfig.builder().build() : config;
    this.lookbackPeriod =
        effective.getLookbackPeriod() > 0 ? effective.getLookbackPeriod() : DEFAULT_LOOKBACK_PERIOD;
    this.priceTolerance =
        effective.getPriceTolerance() >= 0.0
            ? effective.getPriceTolerance()
            : DEFAULT_PRICE_TOLERANCE;
  }

  public Optional<ResistanceLevel> findResistance(String symbol, List<StockOHLCV> candles) {
    List<ResistanceLevel> levels = findAllResistances(symbol, candles);
    return levels.isEmpty() ? Optional.empty() : Optional.of(levels.getFirst());
  }

  public List<ResistanceLevel> findAllResistances(String symbol, List<StockOHLCV> candles) {
    return findAllResistances(symbol, candles, lookbackPeriod);
  }

  public List<ResistanceLevel> findAllResistances(
      String symbol, List<StockOHLCV> candles, int lookback) {
    List<StockOHLCV> window = prepareWindow(candles, lookback > 0 ? lookback : lookbackPeriod);
    if (window.size() < 2) {
      log.debug("Insufficient candles to detect resistance for symbol={}", symbol);
      return List.of();
    }

    Map<Double, ResistanceLevel> uniqueByPrice = new LinkedHashMap<>();
    for (StockOHLCV candle : window) {
      evaluateCandidate(window, highOf(candle))
          .ifPresent(level -> uniqueByPrice.putIfAbsent(level.price(), level));
    }

    List<ResistanceLevel> ranked = deduplicate(window, new ArrayList<>(uniqueByPrice.values()));
    ranked.sort(levelComparator(window));
    log.debug("Detected {} resistance levels for symbol={}", ranked.size(), symbol);
    return List.copyOf(ranked);
  }

  public boolean hasResistance(String symbol, List<StockOHLCV> candles) {
    return !findAllResistances(symbol, candles).isEmpty();
  }

  public boolean isResistance(String symbol, List<StockOHLCV> candles, double price) {
    if (!Double.isFinite(price)) {
      return false;
    }
    List<StockOHLCV> window = prepareWindow(candles, lookbackPeriod);
    if (window.size() < 2) {
      log.debug("Insufficient candles to validate resistance price for symbol={}", symbol);
      return false;
    }
    return selectBestGroup(window, price).isPresent();
  }

  /**
   * A candle touches resistance when its high reaches the tolerance zone and its body stays
   * strictly below the lower boundary of that zone.
   */
  public boolean isResistanceTouch(StockOHLCV candle, double resistance, double tolerance) {
    if (!hasPrices(candle) || !Double.isFinite(resistance) || !Double.isFinite(tolerance)) {
      return false;
    }
    double lowerBoundary = resistance - tolerance;
    double bodyHigh = Math.max(openOf(candle), closeOf(candle));
    return highOf(candle) >= lowerBoundary && bodyHigh < lowerBoundary;
  }

  /** Intermediary candles must close strictly below the resistance price. */
  public boolean isValidIntermediary(StockOHLCV candle, double resistance) {
    return hasPrices(candle) && Double.isFinite(resistance) && closeOf(candle) < resistance;
  }

  private Optional<ResistanceLevel> evaluateCandidate(List<StockOHLCV> window, double seedHigh) {
    Optional<Double> resistance = stabilizeResistance(window, seedHigh);
    if (resistance.isEmpty()) {
      return Optional.empty();
    }
    return selectBestGroup(window, resistance.get());
  }

  private Optional<Double> stabilizeResistance(List<StockOHLCV> window, double seedHigh) {
    double resistance = seedHigh;
    for (int pass = 0; pass < window.size(); pass++) {
      List<Integer> touches = findTouchIndices(window, resistance);
      if (touches.size() < 2) {
        return Optional.empty();
      }
      double lowestTouchHigh = lowestHigh(window, touches);
      if (Double.compare(lowestTouchHigh, resistance) == 0) {
        return Optional.of(resistance);
      }
      resistance = lowestTouchHigh;
    }
    return Optional.empty();
  }

  private Optional<ResistanceLevel> selectBestGroup(List<StockOHLCV> window, double resistance) {
    List<Integer> touches = findTouchIndices(window, resistance);
    if (touches.size() < 2) {
      return Optional.empty();
    }

    ResistanceLevel best = null;
    for (List<Integer> group : splitTouchGroups(window, touches, resistance)) {
      if (!isValidTouchGroup(group)) {
        continue;
      }
      ResistanceLevel candidate = toLevel(window, group, resistance);
      if (best == null || levelComparator(window).compare(candidate, best) < 0) {
        best = candidate;
      }
    }
    return Optional.ofNullable(best);
  }

  private List<Integer> findTouchIndices(List<StockOHLCV> window, double resistance) {
    List<Integer> touches = new ArrayList<>();
    for (int i = 0; i < window.size(); i++) {
      if (isResistanceTouch(window.get(i), resistance, priceTolerance)) {
        touches.add(i);
      }
    }
    return touches;
  }

  private List<List<Integer>> splitTouchGroups(
      List<StockOHLCV> window, List<Integer> touches, double resistance) {
    List<List<Integer>> groups = new ArrayList<>();
    List<Integer> current = new ArrayList<>();
    current.add(touches.getFirst());

    for (int i = 1; i < touches.size(); i++) {
      int previous = touches.get(i - 1);
      int next = touches.get(i);
      if (intermediariesHold(window, previous, next, resistance)) {
        current.add(next);
      } else {
        groups.add(current);
        current = new ArrayList<>();
        current.add(next);
      }
    }
    groups.add(current);
    return groups;
  }

  private boolean intermediariesHold(
      List<StockOHLCV> window, int firstTouch, int secondTouch, double resistance) {
    for (int i = firstTouch + 1; i < secondTouch; i++) {
      if (!isValidIntermediary(window.get(i), resistance)) {
        return false;
      }
    }
    return true;
  }

  private boolean isValidTouchGroup(List<Integer> group) {
    if (group.size() >= MIN_TOUCHES_FOR_CLOSE_GAPS) {
      return true;
    }
    if (group.size() != 2) {
      return false;
    }
    int gap = group.get(1) - group.get(0) - 1;
    return gap > WIDE_SEPARATION_GAP;
  }

  private ResistanceLevel toLevel(List<StockOHLCV> window, List<Integer> group, double resistance) {
    List<LocalDate> dates = new ArrayList<>(group.size());
    for (int index : group) {
      dates.add(window.get(index).getDate());
    }
    return new ResistanceLevel(resistance, priceTolerance, group.size(), dates);
  }

  private List<ResistanceLevel> deduplicate(List<StockOHLCV> window, List<ResistanceLevel> levels) {
    List<ResistanceLevel> ranked = new ArrayList<>(levels);
    ranked.sort(levelComparator(window));
    List<ResistanceLevel> kept = new ArrayList<>();
    for (ResistanceLevel candidate : ranked) {
      if (kept.stream().noneMatch(existing -> zonesOverlap(existing, candidate))) {
        kept.add(candidate);
      }
    }
    return kept;
  }

  private boolean zonesOverlap(ResistanceLevel left, ResistanceLevel right) {
    return Math.abs(left.price() - right.price()) <= priceTolerance;
  }

  private Comparator<ResistanceLevel> levelComparator(List<StockOHLCV> window) {
    return Comparator.comparingInt(ResistanceLevel::touchCount)
        .reversed()
        .thenComparing(
            Comparator.comparingInt((ResistanceLevel level) -> separation(window, level))
                .reversed())
        .thenComparing(this::lastTouchDate, Comparator.reverseOrder());
  }

  private int separation(List<StockOHLCV> window, ResistanceLevel level) {
    List<LocalDate> dates = level.touchDates();
    if (dates.size() < 2) {
      return 0;
    }
    return indexOfDate(window, dates.getLast()) - indexOfDate(window, dates.getFirst());
  }

  private static int indexOfDate(List<StockOHLCV> window, LocalDate date) {
    for (int i = 0; i < window.size(); i++) {
      if (date.equals(window.get(i).getDate())) {
        return i;
      }
    }
    return -1;
  }

  private LocalDate lastTouchDate(ResistanceLevel level) {
    List<LocalDate> dates = level.touchDates();
    return dates.isEmpty() ? LocalDate.MIN : dates.getLast();
  }

  private List<StockOHLCV> prepareWindow(List<StockOHLCV> candles, int lookback) {
    if (candles == null || candles.isEmpty()) {
      return List.of();
    }
    List<StockOHLCV> usable = new ArrayList<>();
    for (StockOHLCV candle : candles) {
      if (hasPrices(candle) && candle.getDate() != null) {
        usable.add(candle);
      }
    }
    usable.sort(Comparator.comparing(StockOHLCV::getDate));
    if (usable.size() <= lookback) {
      return usable;
    }
    return new ArrayList<>(usable.subList(usable.size() - lookback, usable.size()));
  }

  private static double lowestHigh(List<StockOHLCV> window, List<Integer> touches) {
    double lowest = highOf(window.get(touches.getFirst()));
    for (int index : touches) {
      lowest = Math.min(lowest, highOf(window.get(index)));
    }
    return lowest;
  }

  private static boolean hasPrices(StockOHLCV candle) {
    return candle != null
        && candle.getOpen() != null
        && candle.getHigh() != null
        && candle.getClose() != null;
  }

  private static double openOf(StockOHLCV candle) {
    return candle.getOpen().doubleValue();
  }

  private static double highOf(StockOHLCV candle) {
    return candle.getHigh().doubleValue();
  }

  private static double closeOf(StockOHLCV candle) {
    return candle.getClose().doubleValue();
  }
}
