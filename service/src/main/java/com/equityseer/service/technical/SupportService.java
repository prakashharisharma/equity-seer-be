package com.equityseer.service.technical;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.SupportLevel;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Detects horizontal support from OHLCV candles.
 *
 * <p>A touch is a downside rejection: the low reaches the support zone and the candle body stays
 * strictly above that zone. Intermediary candles must close strictly above the support price.
 */
@Service
public class SupportService {

  static final int DEFAULT_LOOKBACK_PERIOD = 36;
  static final double DEFAULT_PRICE_TOLERANCE = 1.0;
  static final int MIN_REJECTION_TOUCHES = 3;

  private final int lookbackPeriod;
  private final double priceTolerance;

  public SupportService() {
    this.lookbackPeriod = DEFAULT_LOOKBACK_PERIOD;
    this.priceTolerance = DEFAULT_PRICE_TOLERANCE;
  }

  public List<SupportLevel> findAllSupports(String symbol, List<StockOHLCV> candles) {
    List<StockOHLCV> window = prepareWindow(candles);
    if (window.size() < 2) {
      return List.of();
    }

    Map<Double, SupportLevel> uniqueByPrice = new LinkedHashMap<>();
    for (StockOHLCV candle : window) {
      evaluateCandidate(window, lowOf(candle))
          .ifPresent(level -> uniqueByPrice.putIfAbsent(level.price(), level));
    }
    return List.copyOf(uniqueByPrice.values());
  }

  public boolean hasRejectedSupport(String symbol, List<StockOHLCV> candles, double close) {
    for (SupportLevel level : findAllSupports(symbol, candles)) {
      if (level.touchCount() > 2 && close > level.price()) {
        return true;
      }
    }
    return false;
  }

  public boolean isSupportTouch(StockOHLCV candle, double support, double tolerance) {
    if (!hasPrices(candle) || !Double.isFinite(support) || !Double.isFinite(tolerance)) {
      return false;
    }
    double upperBoundary = support + tolerance;
    double bodyLow = Math.min(openOf(candle), closeOf(candle));
    return lowOf(candle) <= upperBoundary && bodyLow > upperBoundary;
  }

  public boolean isValidIntermediary(StockOHLCV candle, double support) {
    return hasPrices(candle) && Double.isFinite(support) && closeOf(candle) > support;
  }

  private Optional<SupportLevel> evaluateCandidate(List<StockOHLCV> window, double seedLow) {
    Optional<Double> support = stabilizeSupport(window, seedLow);
    if (support.isEmpty()) {
      return Optional.empty();
    }
    return selectBestGroup(window, support.get());
  }

  private Optional<Double> stabilizeSupport(List<StockOHLCV> window, double seedLow) {
    double support = seedLow;
    for (int pass = 0; pass < window.size(); pass++) {
      List<Integer> touches = findTouchIndices(window, support);
      if (touches.size() < MIN_REJECTION_TOUCHES) {
        return Optional.empty();
      }
      double highestTouchLow = highestLow(window, touches);
      if (Double.compare(highestTouchLow, support) == 0) {
        return Optional.of(support);
      }
      support = highestTouchLow;
    }
    return Optional.empty();
  }

  private Optional<SupportLevel> selectBestGroup(List<StockOHLCV> window, double support) {
    List<Integer> touches = findTouchIndices(window, support);
    SupportLevel best = null;
    for (List<Integer> group : splitTouchGroups(window, touches, support)) {
      if (group.size() < MIN_REJECTION_TOUCHES) {
        continue;
      }
      SupportLevel candidate = toLevel(window, group, support);
      if (best == null || candidate.touchCount() > best.touchCount()) {
        best = candidate;
      }
    }
    return Optional.ofNullable(best);
  }

  private List<Integer> findTouchIndices(List<StockOHLCV> window, double support) {
    List<Integer> touches = new ArrayList<>();
    for (int i = 0; i < window.size(); i++) {
      if (isSupportTouch(window.get(i), support, priceTolerance)) {
        touches.add(i);
      }
    }
    return touches;
  }

  private List<List<Integer>> splitTouchGroups(
      List<StockOHLCV> window, List<Integer> touches, double support) {
    List<List<Integer>> groups = new ArrayList<>();
    List<Integer> current = new ArrayList<>();
    if (touches.isEmpty()) {
      return groups;
    }
    current.add(touches.getFirst());
    for (int i = 1; i < touches.size(); i++) {
      int previous = touches.get(i - 1);
      int next = touches.get(i);
      if (intermediariesHold(window, previous, next, support)) {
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
      List<StockOHLCV> window, int firstTouch, int secondTouch, double support) {
    for (int i = firstTouch + 1; i < secondTouch; i++) {
      if (!isValidIntermediary(window.get(i), support)) {
        return false;
      }
    }
    return true;
  }

  private SupportLevel toLevel(List<StockOHLCV> window, List<Integer> group, double support) {
    List<LocalDate> dates = new ArrayList<>(group.size());
    for (int index : group) {
      dates.add(window.get(index).getDate());
    }
    return new SupportLevel(support, priceTolerance, group.size(), dates);
  }

  private List<StockOHLCV> prepareWindow(List<StockOHLCV> candles) {
    if (candles == null || candles.isEmpty()) {
      return List.of();
    }
    List<StockOHLCV> usable = new ArrayList<>();
    for (StockOHLCV candle : candles) {
      if (hasPrices(candle) && candle.getDate() != null && candle.getLow() != null) {
        usable.add(candle);
      }
    }
    usable.sort(Comparator.comparing(StockOHLCV::getDate));
    if (usable.size() <= lookbackPeriod) {
      return usable;
    }
    return new ArrayList<>(usable.subList(usable.size() - lookbackPeriod, usable.size()));
  }

  private static double highestLow(List<StockOHLCV> window, List<Integer> touches) {
    double highest = lowOf(window.get(touches.getFirst()));
    for (int index : touches) {
      highest = Math.max(highest, lowOf(window.get(index)));
    }
    return highest;
  }

  private static boolean hasPrices(StockOHLCV candle) {
    return candle != null
        && candle.getOpen() != null
        && candle.getHigh() != null
        && candle.getLow() != null
        && candle.getClose() != null;
  }

  private static double openOf(StockOHLCV candle) {
    return candle.getOpen().doubleValue();
  }

  private static double lowOf(StockOHLCV candle) {
    return candle.getLow().doubleValue();
  }

  private static double closeOf(StockOHLCV candle) {
    return candle.getClose().doubleValue();
  }
}
