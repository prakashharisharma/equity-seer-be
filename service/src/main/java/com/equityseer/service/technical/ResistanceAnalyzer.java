package com.equityseer.service.technical;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.ResistanceFilterResult;
import com.equityseer.modal.SupportFilterResult;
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
 * <p>Among the last 4 completed candles, take the highs that sit above the bodies (opens and
 * closes) of those 4 candles, ignoring a green candle that closed above the high and the red candle
 * after it that closed back below. The resistance line is the lowest of those highs; the touch
 * limit is the line minus 1.7%. A close above the line breaks the resistance unless that candle is
 * green and the next candle is red and closes back below the line. Over the last 20 candles,
 * starting from the first close below the line after the last break, a candle respects the
 * resistance when it closes below the line and either opened at or below the line with its high at
 * or above the touch limit, or follows a green candle that opened below the line and closed above
 * it. A candle that opens above the line and closes below it is a breakdown, not a respect. Every
 * respecting candle counts, and a valid resistance needs at least 3 respects, or exactly 2 with at
 * least 3 candles between them. The flip count is the respect count of the horizontal support in
 * place just before the breakdown candle below the line; it does not affect validity.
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
  static final int PAIR_MIN_GAP = 3;

  private final StockOHLCVService stockOHLCVService;

  /** Horizontal resistance on {@code timeFrame} candles completed by {@code asOf}. */
  public ResistanceFilterResult horizontalResistance(
      String symbol, TimeFrame timeFrame, LocalDate asOf) {
    LocalDate end = CompletedCandleSelector.completedEnd(timeFrame, asOf);
    log.debug("{} resistance {} as of {} uses candles up to {}", symbol, timeFrame, asOf, end);
    int count = LOOKBACK + MAX_STEP_BACK + 1;
    return horizontalResistance(stockOHLCVService.getAdjusted(symbol, timeFrame, count, end));
  }

  /**
   * Horizontal resistance from completed candles of any single timeframe, in any order. When the
   * latest window has no valid resistance, steps back one candle at a time, up to 20 times, draws
   * the line from the earlier window, and returns the first resistance that the candles after its
   * window have not broken and that is valid with touches counted through the latest candle.
   * Returns the latest window's result when no earlier window qualifies.
   */
  public ResistanceFilterResult horizontalResistance(List<StockOHLCV> candles) {
    return stepBack(chronological(candles), true);
  }

  /**
   * Horizontal resistance with step-back on chronological candles, without logging and with a flip
   * count of 0. Used by {@link SupportAnalyzer} for its flip count.
   */
  static ResistanceFilterResult quietHorizontalResistance(List<StockOHLCV> ordered) {
    return stepBack(ordered, false);
  }

  private static ResistanceFilterResult stepBack(List<StockOHLCV> ordered, boolean report) {
    String symbol = ordered.isEmpty() ? "" : ordered.get(0).getSymbol();
    ResistanceFilterResult newest = null;
    for (int step = 0; step <= MAX_STEP_BACK; step++) {
      int end = ordered.size() - step;
      if (step > 0 && end < SEED_CANDLES) {
        break;
      }
      List<StockOHLCV> later = ordered.subList(end, ordered.size());
      ResistanceFilterResult result = evaluate(symbol, ordered.subList(0, end), later, report);
      if (result.valid() && holdsAfter(symbol, later, result.resistance(), report)) {
        if (report) {
          log.debug("{} resistance result, stepped back {}: {}", symbol, step, result);
        }
        return result;
      }
      newest = newest == null ? result : newest;
    }
    if (report) {
      log.debug("{} resistance result: {}", symbol, newest);
    }
    return newest;
  }

  /** Horizontal resistance on the latest 20 candles only, without stepping back. */
  ResistanceFilterResult horizontalResistanceInWindow(List<StockOHLCV> candles) {
    List<StockOHLCV> window = latest(chronological(candles), LOOKBACK);
    return evaluate(window.isEmpty() ? "" : window.get(0).getSymbol(), window, List.of(), true);
  }

  private static boolean holdsAfter(
      String symbol, List<StockOHLCV> later, double line, boolean report) {
    for (int i = 0; i < later.size(); i++) {
      if (closeOf(later.get(i)) > line && !rejectedBelow(later, i, line)) {
        if (report) {
          log.debug(
              "{} resistance {} broken later by close {} on {}",
              symbol,
              price(line),
              price(closeOf(later.get(i))),
              dateOf(later, i));
        }
        return false;
      }
    }
    return true;
  }

  private static ResistanceFilterResult evaluate(
      String symbol, List<StockOHLCV> history, List<StockOHLCV> later, boolean report) {
    List<StockOHLCV> window = latest(history, LOOKBACK);
    List<StockOHLCV> seed = latest(window, SEED_CANDLES);
    double line = seedLine(window, seed.size());
    if (report) {
      logSeed(symbol, window, seed, line);
    }
    if (Double.isNaN(line)) {
      return ResistanceFilterResult.invalid(0.0, 0, "no high above highest body in last 4");
    }
    double touchLimit = line * (1.0 - TOUCH_PCT / 100.0);
    int lastBreak = lastBreakAbove(window, line);
    int start = firstCloseBelow(window, line, lastBreak + 1);
    if (report) {
      logLine(symbol, window, line, touchLimit, lastBreak, start);
    }
    if (start < 0) {
      return ResistanceFilterResult.invalid(line, 0, "no close below resistance");
    }
    List<StockOHLCV> scored = new ArrayList<>(window.subList(start, window.size()));
    scored.addAll(later);
    List<Integer> touches = touchIndices(scored, line, touchLimit);
    if (report) {
      log.debug("{} resistance touches: {}", symbol, describeTouches(scored, touches));
    }
    int offset = history.size() - window.size();
    int flipCount = report ? flipCount(symbol, history, offset + start, line) : 0;
    int respectCount = touches.size();
    if (respectCount < MIN_RESPECT_COUNT && !isSpacedPair(touches)) {
      return ResistanceFilterResult.invalid(line, respectCount, "respect count below 3")
          .withFlipCount(flipCount);
    }
    return ResistanceFilterResult.valid(line, respectCount).withFlipCount(flipCount);
  }

  private static boolean isSpacedPair(List<Integer> touches) {
    return touches.size() == 2 && touches.get(1) - touches.get(0) - 1 >= PAIR_MIN_GAP;
  }

  /**
   * Respect count of the support in place when the resistance line was broken down. Traverses back
   * from the first close below the line to the breakdown candle, the close below that follows a
   * close at or above the line, and checks horizontal support on the candles before it. Returns 0
   * when the candles start below the line or the breakdown candle does not close below that
   * support.
   */
  private static int flipCount(String symbol, List<StockOHLCV> history, int start, double line) {
    int breakdown = start;
    while (breakdown > 0 && closeOf(history.get(breakdown - 1)) < line) {
      breakdown--;
    }
    if (breakdown == 0) {
      log.debug("{} resistance flips: no breakdown below {} found", symbol, price(line));
      return 0;
    }
    SupportFilterResult prior =
        SupportAnalyzer.quietHorizontalSupport(history.subList(0, breakdown));
    boolean broken = closeOf(history.get(breakdown)) < prior.support();
    log.debug(
        "{} resistance flips: breakdown on {} close {} {} prior support {} with {} touches",
        symbol,
        dateOf(history, breakdown),
        price(closeOf(history.get(breakdown))),
        broken ? "below" : "not below",
        price(prior.support()),
        prior.respectCount());
    return broken ? prior.respectCount() : 0;
  }

  private static void logLine(
      String symbol,
      List<StockOHLCV> window,
      double line,
      double touchLimit,
      int lastBreak,
      int start) {
    if (lastBreak >= 0) {
      log.debug(
          "{} resistance last broken by close {} on {}",
          symbol,
          price(closeOf(window.get(lastBreak))),
          dateOf(window, lastBreak));
    }
    log.debug(
        "{} resistance={} threshold={} zone={} scoringFrom={}",
        symbol,
        price(line),
        price(line),
        price(touchLimit),
        start < 0 ? "none" : dateOf(window, start));
  }

  /**
   * Lowest high of the last {@code seedSize} candles in {@code window} that sits above every body
   * among them, ignoring a green candle that closed above that high and the red candle after it
   * that closed back below. NaN when no high qualifies.
   */
  private static double seedLine(List<StockOHLCV> window, int seedSize) {
    int from = window.size() - seedSize;
    List<Double> highs = new ArrayList<>();
    for (int i = from; i < window.size(); i++) {
      highs.add(highOf(window.get(i)));
    }
    highs.sort(Comparator.naturalOrder());
    for (double high : highs) {
      if (clearsBodies(window, from, high)) {
        return high;
      }
    }
    return Double.NaN;
  }

  private static boolean clearsBodies(List<StockOHLCV> window, int from, double line) {
    for (int i = from; i < window.size(); i++) {
      StockOHLCV candle = window.get(i);
      boolean bodyReaches = Math.max(openOf(candle), closeOf(candle)) >= line;
      if (bodyReaches && !inPopAndReject(window, i, line)) {
        return false;
      }
    }
    return true;
  }

  private static boolean inPopAndReject(List<StockOHLCV> window, int index, double line) {
    return popThenReject(window, index, line)
        || (index > 0 && popThenReject(window, index - 1, line));
  }

  private static boolean popThenReject(List<StockOHLCV> window, int index, double line) {
    return poppedAbove(window.get(index), line) && rejectedBelow(window, index, line);
  }

  private static int lastBreakAbove(List<StockOHLCV> window, double line) {
    for (int i = window.size() - 1; i >= 0; i--) {
      if (closeOf(window.get(i)) > line && !rejectedBelow(window, i, line)) {
        return i;
      }
    }
    return -1;
  }

  private static int firstCloseBelow(List<StockOHLCV> window, double line, int from) {
    for (int i = from; i < window.size(); i++) {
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
      String symbol, List<StockOHLCV> window, List<StockOHLCV> seed, double line) {
    if (!log.isDebugEnabled() || window.isEmpty()) {
      return;
    }
    log.debug(
        "{} resistance window {}..{} seed {}..{} highs={} line={}",
        symbol,
        dateOf(window, 0),
        dateOf(window, window.size() - 1),
        dateOf(seed, 0),
        dateOf(seed, seed.size() - 1),
        seed.stream().map(candle -> price(highOf(candle))).toList(),
        Double.isNaN(line) ? "none" : price(line));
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

  private static double lowOf(StockOHLCV candle) {
    return candle.getLow().doubleValue();
  }

  private static double closeOf(StockOHLCV candle) {
    return candle.getClose().doubleValue();
  }
}
