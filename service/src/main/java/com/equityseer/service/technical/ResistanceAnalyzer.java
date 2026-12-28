package com.equityseer.service.technical;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.ResistanceFilterResult;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.type.TimeFrame;
import com.equityseer.util.CompletedCandleSelector;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Horizontal resistance on any timeframe, the mirror of {@link SupportAnalyzer#horizontalSupport}.
 *
 * <p>Among the last 4 completed candles, take the highs that sit above the highest body of those 4
 * candles (the maximum of their opens and closes). The resistance line is the lowest of those
 * highs; the touch limit is the line minus 1.7%. Over the last 20 candles, starting from the first
 * candle that closes below the line, a candle respects the resistance when it closes below the line
 * and either opened at or below the line with its high at or above the touch limit, or follows a
 * green candle that opened below the line and closed above it. A candle that opens above the line
 * and closes below it is a breakdown, not a respect. Any close above the line invalidates the
 * resistance unless that candle is green and the next candle is red and closes back below the line.
 * Every respecting candle counts, and a valid resistance needs at least 3 respects.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResistanceAnalyzer {

  static final int LOOKBACK = 20;
  static final int SEED_CANDLES = 4;
  static final double TOUCH_PCT = 1.7;
  static final int MIN_RESPECT_COUNT = 3;
  static final int MAX_STEP_BACK = 20;

  private final StockOHLCVService stockOHLCVService;

  /** Horizontal resistance on {@code timeFrame} candles completed by {@code asOf}. */
  public ResistanceFilterResult horizontalResistance(
      String symbol, TimeFrame timeFrame, LocalDate asOf) {
    LocalDate end = CompletedCandleSelector.completedEnd(timeFrame, asOf);
    log.debug("{} resistance {} as of {} uses candles up to {}", symbol, timeFrame, asOf, end);
    int count = LOOKBACK + MAX_STEP_BACK + 1;
    return horizontalResistance(stockOHLCVService.get(symbol, timeFrame, count, end));
  }

  /**
   * Horizontal resistance from completed candles of any single timeframe, in any order. When the
   * latest window has no valid resistance, steps back one candle at a time, up to 20 times, and
   * returns the first valid resistance that the candles after its window have not broken. Returns
   * the latest window's result when no earlier window qualifies.
   */
  public ResistanceFilterResult horizontalResistance(List<StockOHLCV> candles) {
    List<StockOHLCV> ordered = chronological(candles);
    String symbol = ordered.isEmpty() ? "" : ordered.get(0).getSymbol();
    ResistanceFilterResult newest = null;
    for (int step = 0; step <= MAX_STEP_BACK; step++) {
      int end = ordered.size() - step;
      if (step > 0 && end < SEED_CANDLES) {
        break;
      }
      ResistanceFilterResult result = evaluate(symbol, latest(ordered.subList(0, end), LOOKBACK));
      if (result.valid()
          && holdsAfter(symbol, ordered.subList(end, ordered.size()), result.resistance())) {
        log.debug("{} resistance result, stepped back {}: {}", symbol, step, result);
        return result;
      }
      newest = newest == null ? result : newest;
    }
    log.debug("{} resistance result: {}", symbol, newest);
    return newest;
  }

  /** Horizontal resistance on the latest 20 candles only, without stepping back. */
  ResistanceFilterResult horizontalResistanceInWindow(List<StockOHLCV> candles) {
    List<StockOHLCV> window = latest(chronological(candles), LOOKBACK);
    return evaluate(window.isEmpty() ? "" : window.get(0).getSymbol(), window);
  }

  private static boolean holdsAfter(String symbol, List<StockOHLCV> later, double line) {
    for (int i = 0; i < later.size(); i++) {
      if (closeOf(later.get(i)) > line && !rejectedBelow(later, i, line)) {
        log.debug(
            "{} resistance {} broken later by close {} on {}",
            symbol,
            price(line),
            price(closeOf(later.get(i))),
            dateOf(later, i));
        return false;
      }
    }
    return true;
  }

  private static ResistanceFilterResult evaluate(String symbol, List<StockOHLCV> window) {
    List<StockOHLCV> seed = latest(window, SEED_CANDLES);
    double highestBody = highestBody(seed);
    List<Double> seedHighs = highsAbove(seed, highestBody);
    logSeed(symbol, window, seed, highestBody, seedHighs);
    if (seedHighs.isEmpty()) {
      return ResistanceFilterResult.invalid(0.0, 0, "no high above highest body in last 4");
    }
    double line = seedHighs.get(0);
    double touchLimit = line * (1.0 - TOUCH_PCT / 100.0);
    int start = firstCloseBelow(window, line);
    log.debug(
        "{} resistance={} threshold={} zone={} scoringFrom={}",
        symbol,
        price(line),
        price(line),
        price(touchLimit),
        start < 0 ? "none" : dateOf(window, start));
    if (start < 0) {
      return ResistanceFilterResult.invalid(line, 0, "no close below resistance");
    }
    List<StockOHLCV> scored = window.subList(start, window.size());
    for (int i = 0; i < scored.size(); i++) {
      if (closeOf(scored.get(i)) > line && !rejectedBelow(scored, i, line)) {
        log.debug(
            "{} broken by close {} on {}",
            symbol,
            price(closeOf(scored.get(i))),
            dateOf(scored, i));
        return ResistanceFilterResult.invalid(line, 0, "close above resistance");
      }
    }
    List<Integer> touches = touchIndices(scored, line, touchLimit);
    if (log.isDebugEnabled()) {
      log.debug("{} resistance touches: {}", symbol, describeTouches(scored, touches));
    }
    int respectCount = touches.size();
    if (respectCount < MIN_RESPECT_COUNT) {
      return ResistanceFilterResult.invalid(line, respectCount, "respect count below 3");
    }
    return ResistanceFilterResult.valid(line, respectCount);
  }

  private static double highestBody(List<StockOHLCV> seed) {
    double highestBody = -Double.MAX_VALUE;
    for (StockOHLCV candle : seed) {
      highestBody = Math.max(highestBody, Math.max(openOf(candle), closeOf(candle)));
    }
    return highestBody;
  }

  private static List<Double> highsAbove(List<StockOHLCV> seed, double highestBody) {
    List<Double> highs = new ArrayList<>();
    for (StockOHLCV candle : seed) {
      if (highOf(candle) > highestBody) {
        highs.add(highOf(candle));
      }
    }
    highs.sort(Comparator.naturalOrder());
    return highs;
  }

  private static int firstCloseBelow(List<StockOHLCV> window, double line) {
    for (int i = 0; i < window.size(); i++) {
      if (closeOf(window.get(i)) < line) {
        return i;
      }
    }
    return -1;
  }

  private static boolean rejectedBelow(List<StockOHLCV> window, int index, double line) {
    if (index + 1 >= window.size() || !isGreen(window.get(index))) {
      return false;
    }
    StockOHLCV next = window.get(index + 1);
    return isRed(next) && closeOf(next) < line;
  }

  private static List<Integer> touchIndices(
      List<StockOHLCV> window, double line, double touchLimit) {
    List<Integer> touches = new ArrayList<>();
    for (int i = 0; i < window.size(); i++) {
      StockOHLCV candle = window.get(i);
      boolean closesBelow = closeOf(candle) < line;
      boolean wickTouch = openOf(candle) <= line && highOf(candle) >= touchLimit;
      boolean rejection = i > 0 && poppedAbove(window.get(i - 1), line);
      if (closesBelow && (wickTouch || rejection)) {
        touches.add(i);
      }
    }
    return touches;
  }

  private static boolean poppedAbove(StockOHLCV candle, double line) {
    return isGreen(candle) && openOf(candle) < line && closeOf(candle) > line;
  }

  private static void logSeed(
      String symbol,
      List<StockOHLCV> window,
      List<StockOHLCV> seed,
      double highestBody,
      List<Double> seedHighs) {
    if (!log.isDebugEnabled() || window.isEmpty()) {
      return;
    }
    log.debug(
        "{} resistance window {}..{} seed {}..{} highestBody={} highsAboveBody={}",
        symbol,
        dateOf(window, 0),
        dateOf(window, window.size() - 1),
        dateOf(seed, 0),
        dateOf(seed, seed.size() - 1),
        price(highestBody),
        seedHighs.stream().map(ResistanceAnalyzer::price).toList());
  }

  private static List<String> describeTouches(List<StockOHLCV> scored, List<Integer> touches) {
    List<String> described = new ArrayList<>();
    for (int index : touches) {
      StockOHLCV candle = scored.get(index);
      described.add(
          candle.getDate() + "(H=" + price(highOf(candle)) + ",C=" + price(closeOf(candle)) + ")");
    }
    return described;
  }

  private static List<StockOHLCV> latest(List<StockOHLCV> ordered, int count) {
    if (ordered.size() <= count) {
      return ordered;
    }
    return ordered.subList(ordered.size() - count, ordered.size());
  }

  private static List<StockOHLCV> chronological(List<StockOHLCV> candles) {
    List<StockOHLCV> ordered = new ArrayList<>();
    if (candles == null) {
      return ordered;
    }
    for (StockOHLCV candle : candles) {
      if (hasPrices(candle) && candle.getDate() != null) {
        ordered.add(candle);
      }
    }
    ordered.sort(Comparator.comparing(StockOHLCV::getDate));
    return ordered;
  }

  private static boolean hasPrices(StockOHLCV candle) {
    return candle != null
        && candle.getOpen() != null
        && candle.getHigh() != null
        && candle.getLow() != null
        && candle.getClose() != null;
  }

  private static boolean isRed(StockOHLCV candle) {
    return closeOf(candle) < openOf(candle);
  }

  private static boolean isGreen(StockOHLCV candle) {
    return closeOf(candle) > openOf(candle);
  }

  private static LocalDate dateOf(List<StockOHLCV> candles, int index) {
    return candles.get(index).getDate();
  }

  private static String price(double value) {
    return String.format("%.2f", value);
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
