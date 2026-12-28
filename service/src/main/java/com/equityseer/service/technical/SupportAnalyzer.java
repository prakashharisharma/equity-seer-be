package com.equityseer.service.technical;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.ResistanceFilterResult;
import com.equityseer.modal.SupportFilterResult;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.type.MovingAverage;
import com.equityseer.type.TimeFrame;
import com.equityseer.util.CompletedCandleSelector;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Support checks shared by strategies: horizontal support and support along a moving average, on
 * any timeframe.
 *
 * <p>Horizontal ({@link #horizontalSupport}): among the last 4 completed candles, take the lows
 * that sit below the bodies (opens and closes) of those 4 candles, ignoring a red candle that
 * closed below the low and the green candle after it that closed back above. The support line is
 * the highest of those lows; the touch limit is the line plus 1.7%. A close below the line breaks
 * the support unless that candle is red and the next candle is green and closes back above the
 * line. Over the last 20 candles, starting from the first close above the line after the last
 * break, a candle respects the support when it closes above the line and either opened at or above
 * the line with its low at or below the touch limit, or follows a red candle that opened above the
 * line and closed below it. A candle that opens below the line and closes above it is a breakout,
 * not a respect. Every respecting candle counts, adjacent or not, and a valid support needs at
 * least 3 respects, or exactly 2 with at least 3 candles between them. The flip count is the
 * respect count of the horizontal resistance in place just before the breakout candle above the
 * line; it does not affect validity.
 *
 * <p>Moving average ({@link #maSupport}): checks EMA20, EMA50, SMA100, or SMA200 over the last 36
 * candles, comparing each candle with the average on its own date and using a 1.0% zone around it.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SupportAnalyzer {

  public static final int MA_FETCH_COUNT = 240;
  static final int LOOKBACK = 36;
  static final int MIN_RESPECT_COUNT = 3;
  static final double THRESHOLD_PCT = 1.0;

  static final int HORIZONTAL_LOOKBACK = 20;
  static final int HORIZONTAL_SEED_CANDLES = 4;
  static final double HORIZONTAL_TOUCH_PCT = 1.7;
  static final int HORIZONTAL_MAX_STEP_BACK = 20;
  static final int HORIZONTAL_PAIR_MIN_GAP = 3;

  private final StockOHLCVService stockOHLCVService;
  private final TechnicalAnalysisService technicalAnalysisService;

  /** Horizontal support on {@code timeFrame} candles completed by {@code asOf}. */
  public SupportFilterResult horizontalSupport(String symbol, TimeFrame timeFrame, LocalDate asOf) {
    LocalDate end = CompletedCandleSelector.completedEnd(timeFrame, asOf);
    log.debug("{} horizontal {} as of {} uses candles up to {}", symbol, timeFrame, asOf, end);
    int count = HORIZONTAL_LOOKBACK + HORIZONTAL_MAX_STEP_BACK + 1;
    return horizontalSupport(stockOHLCVService.getAdjusted(symbol, timeFrame, count, end));
  }

  /**
   * Horizontal support from completed candles of any single timeframe, in any order. When the
   * latest window has no valid support, steps back one candle at a time, up to 20 times, draws the
   * line from the earlier window, and returns the first support that the candles after its window
   * have not broken and that is valid with touches counted through the latest candle. Returns the
   * latest window's result when no earlier window qualifies.
   */
  public SupportFilterResult horizontalSupport(List<StockOHLCV> candles) {
    return stepBack(chronological(candles), true);
  }

  /**
   * Horizontal support with step-back on chronological candles, without logging and with a flip
   * count of 0. Used by {@link ResistanceAnalyzer} for its flip count.
   */
  static SupportFilterResult quietHorizontalSupport(List<StockOHLCV> ordered) {
    return stepBack(ordered, false);
  }

  private static SupportFilterResult stepBack(List<StockOHLCV> ordered, boolean report) {
    String symbol = ordered.isEmpty() ? "" : ordered.get(0).getSymbol();
    SupportFilterResult newest = null;
    for (int step = 0; step <= HORIZONTAL_MAX_STEP_BACK; step++) {
      int end = ordered.size() - step;
      if (step > 0 && end < HORIZONTAL_SEED_CANDLES) {
        break;
      }
      List<StockOHLCV> later = ordered.subList(end, ordered.size());
      SupportFilterResult result =
          evaluateHorizontal(symbol, ordered.subList(0, end), later, report);
      if (result.valid() && holdsAfter(symbol, later, result.support(), report)) {
        if (report) {
          log.debug("{} horizontal result, stepped back {}: {}", symbol, step, result);
        }
        return result;
      }
      newest = newest == null ? result : newest;
    }
    if (report) {
      log.debug("{} horizontal result: {}", symbol, newest);
    }
    return newest;
  }

  /** Horizontal support on the latest 20 candles only, without stepping back. */
  SupportFilterResult horizontalSupportInWindow(List<StockOHLCV> candles) {
    List<StockOHLCV> window = latest(chronological(candles), HORIZONTAL_LOOKBACK);
    return evaluateHorizontal(
        window.isEmpty() ? "" : window.get(0).getSymbol(), window, List.of(), true);
  }

  private static boolean holdsAfter(
      String symbol, List<StockOHLCV> later, double line, boolean report) {
    for (int i = 0; i < later.size(); i++) {
      if (closeOf(later.get(i)) < line && !recoveredAbove(later, i, line)) {
        if (report) {
          log.debug(
              "{} support {} broken later by close {} on {}",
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

  private static SupportFilterResult evaluateHorizontal(
      String symbol, List<StockOHLCV> history, List<StockOHLCV> later, boolean report) {
    List<StockOHLCV> window = latest(history, HORIZONTAL_LOOKBACK);
    List<StockOHLCV> seed = latest(window, HORIZONTAL_SEED_CANDLES);
    double line = seedLine(window, seed.size());
    if (report) {
      logSeed(symbol, window, seed, line);
    }
    if (Double.isNaN(line)) {
      return SupportFilterResult.invalid(0.0, 0, "no low below lowest body in last 4");
    }
    double touchLimit = line * (1.0 + HORIZONTAL_TOUCH_PCT / 100.0);
    int lastBreak = lastBreakBelow(window, line);
    int start = firstCloseAbove(window, line, lastBreak + 1);
    if (report) {
      logLine(symbol, window, line, touchLimit, lastBreak, start);
    }
    if (start < 0) {
      return SupportFilterResult.invalid(line, 0, "no close above support");
    }
    List<StockOHLCV> scored = new ArrayList<>(window.subList(start, window.size()));
    scored.addAll(later);
    List<Integer> touches = touchIndices(scored, line, touchLimit);
    if (report) {
      log.debug("{} touches: {}", symbol, describeTouches(scored, touches));
    }
    int offset = history.size() - window.size();
    int flipCount = report ? flipCount(symbol, history, offset + start, line) : 0;
    int respectCount = touches.size();
    if (respectCount < MIN_RESPECT_COUNT && !isSpacedPair(touches)) {
      return SupportFilterResult.invalid(line, respectCount, "respect count below 3")
          .withFlipCount(flipCount);
    }
    return SupportFilterResult.valid(line, respectCount).withFlipCount(flipCount);
  }

  private static boolean isSpacedPair(List<Integer> touches) {
    return touches.size() == 2 && touches.get(1) - touches.get(0) - 1 >= HORIZONTAL_PAIR_MIN_GAP;
  }

  /**
   * Respect count of the resistance in place when the support line was broken out. Traverses back
   * from the first close above the line to the breakout candle, the close above that follows a
   * close at or below the line, and checks horizontal resistance on the candles before it. Returns
   * 0 when the candles start above the line or the breakout candle does not close above that
   * resistance.
   */
  private static int flipCount(String symbol, List<StockOHLCV> history, int start, double line) {
    int breakout = start;
    while (breakout > 0 && closeOf(history.get(breakout - 1)) > line) {
      breakout--;
    }
    if (breakout == 0) {
      log.debug("{} support flips: no breakout above {} found", symbol, price(line));
      return 0;
    }
    ResistanceFilterResult prior =
        ResistanceAnalyzer.quietHorizontalResistance(history.subList(0, breakout));
    boolean broken = closeOf(history.get(breakout)) > prior.resistance();
    log.debug(
        "{} support flips: breakout on {} close {} {} prior resistance {} with {} touches",
        symbol,
        dateOf(history, breakout),
        price(closeOf(history.get(breakout))),
        broken ? "above" : "not above",
        price(prior.resistance()),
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
          "{} last broken by close {} on {}",
          symbol,
          price(closeOf(window.get(lastBreak))),
          dateOf(window, lastBreak));
    }
    log.debug(
        "{} support={} threshold={} zone={} scoringFrom={}",
        symbol,
        price(line),
        price(line),
        price(touchLimit),
        start < 0 ? "none" : dateOf(window, start));
  }

  private static void logSeed(
      String symbol, List<StockOHLCV> window, List<StockOHLCV> seed, double line) {
    if (!log.isDebugEnabled() || window.isEmpty()) {
      return;
    }
    log.debug(
        "{} horizontal window {}..{} seed {}..{} lows={} line={}",
        symbol,
        dateOf(window, 0),
        dateOf(window, window.size() - 1),
        dateOf(seed, 0),
        dateOf(seed, seed.size() - 1),
        seed.stream().map(candle -> price(lowOf(candle))).toList(),
        Double.isNaN(line) ? "none" : price(line));
  }

  private static List<String> describeTouches(List<StockOHLCV> scored, List<Integer> touches) {
    List<String> described = new ArrayList<>();
    for (int index : touches) {
      StockOHLCV candle = scored.get(index);
      described.add(
          candle.getDate() + "(L=" + price(lowOf(candle)) + ",C=" + price(closeOf(candle)) + ")");
    }
    return described;
  }

  private static LocalDate dateOf(List<StockOHLCV> candles, int index) {
    return candles.get(index).getDate();
  }

  private static String price(double value) {
    return String.format("%.2f", value);
  }

  /** Moving-average support on {@code timeFrame} candles up to the candle containing asOf. */
  public SupportFilterResult maSupport(
      String symbol, TimeFrame timeFrame, MovingAverage ma, LocalDate asOf) {
    return maSupport(symbol, stockOHLCVService.get(symbol, timeFrame, MA_FETCH_COUNT, asOf), ma);
  }

  /**
   * Moving-average support ending at the newest of {@code candles}. Pass at least {@link
   * #MA_FETCH_COUNT} candles so slow averages such as SMA200 have values across the lookback.
   */
  public SupportFilterResult maSupport(String symbol, List<StockOHLCV> candles, MovingAverage ma) {
    List<TechnicalIndicator<Double>> points =
        ma.isExponential()
            ? technicalAnalysisService.calculateEMA(symbol, candles, ma.getPeriod())
            : technicalAnalysisService.calculatePriceSMA(symbol, candles, ma.getPeriod());
    return maSupport(candles, byDate(points));
  }

  SupportFilterResult maSupport(List<StockOHLCV> candles, Map<LocalDate, Double> line) {
    List<StockOHLCV> ordered = chronological(candles);
    if (ordered.size() < 2 || line == null) {
      return SupportFilterResult.invalid(0.0, 0, "need two candles");
    }
    StockOHLCV latest = ordered.get(ordered.size() - 1);
    StockOHLCV previous = ordered.get(ordered.size() - 2);
    if (line.get(latest.getDate()) == null || line.get(previous.getDate()) == null) {
      return SupportFilterResult.invalid(0.0, 0, "line missing on latest candles");
    }
    List<StockOHLCV> withLine = new ArrayList<>();
    for (StockOHLCV candle : ordered) {
      if (line.get(candle.getDate()) != null) {
        withLine.add(candle);
      }
    }
    return evaluateLevels(latest(withLine, LOOKBACK), candle -> line.get(candle.getDate()));
  }

  /**
   * Highest low of the last {@code seedSize} candles in {@code window} that sits below every body
   * among them, ignoring a red candle that closed below that low and the green candle after it that
   * closed back above. NaN when no low qualifies.
   */
  private static double seedLine(List<StockOHLCV> window, int seedSize) {
    int from = window.size() - seedSize;
    List<Double> lows = new ArrayList<>();
    for (int i = from; i < window.size(); i++) {
      lows.add(lowOf(window.get(i)));
    }
    lows.sort(Comparator.reverseOrder());
    for (double low : lows) {
      if (clearsBodies(window, from, low)) {
        return low;
      }
    }
    return Double.NaN;
  }

  private static boolean clearsBodies(List<StockOHLCV> window, int from, double line) {
    for (int i = from; i < window.size(); i++) {
      StockOHLCV candle = window.get(i);
      boolean bodyReaches = Math.min(openOf(candle), closeOf(candle)) <= line;
      if (bodyReaches && !inDipAndRecover(window, i, line)) {
        return false;
      }
    }
    return true;
  }

  private static boolean inDipAndRecover(List<StockOHLCV> window, int index, double line) {
    return dipThenRecover(window, index, line)
        || (index > 0 && dipThenRecover(window, index - 1, line));
  }

  private static boolean dipThenRecover(List<StockOHLCV> window, int index, double line) {
    return dippedBelow(window.get(index), line) && recoveredAbove(window, index, line);
  }

  private static int lastBreakBelow(List<StockOHLCV> window, double line) {
    for (int i = window.size() - 1; i >= 0; i--) {
      if (closeOf(window.get(i)) < line && !recoveredAbove(window, i, line)) {
        return i;
      }
    }
    return -1;
  }

  private static int firstCloseAbove(List<StockOHLCV> window, double line, int from) {
    for (int i = from; i < window.size(); i++) {
      if (closeOf(window.get(i)) > line) {
        return i;
      }
    }
    return -1;
  }

  private static boolean recoveredAbove(List<StockOHLCV> window, int index, double line) {
    if (index + 1 >= window.size() || !isRed(window.get(index))) {
      return false;
    }
    StockOHLCV next = window.get(index + 1);
    return isGreen(next) && closeOf(next) > line;
  }

  private static List<Integer> touchIndices(
      List<StockOHLCV> window, double line, double touchLimit) {
    List<Integer> touches = new ArrayList<>();
    for (int i = 0; i < window.size(); i++) {
      StockOHLCV candle = window.get(i);
      boolean closesAbove = closeOf(candle) > line;
      boolean wickTouch = openOf(candle) >= line && lowOf(candle) <= touchLimit;
      boolean reclaim = i > 0 && dippedBelow(window.get(i - 1), line);
      if (closesAbove && (wickTouch || reclaim)) {
        touches.add(i);
      }
    }
    return touches;
  }

  private static boolean dippedBelow(StockOHLCV candle, double line) {
    return isRed(candle) && openOf(candle) > line && closeOf(candle) < line;
  }

  private SupportFilterResult evaluateLevels(
      List<StockOHLCV> window, ToDoubleFunction<StockOHLCV> level) {
    StockOHLCV latest = window.get(window.size() - 1);
    StockOHLCV previous = window.get(window.size() - 2);
    double support = level.applyAsDouble(latest);
    boolean latestHolds = seedHolds(latest, support);
    boolean previousHolds =
        seedHolds(previous, level.applyAsDouble(previous)) || (isRed(previous) && isGreen(latest));
    if (!latestHolds || !previousHolds) {
      return SupportFilterResult.invalid(support, 0, "candle body sits below support");
    }
    return score(window, level, support);
  }

  private SupportFilterResult score(
      List<StockOHLCV> window, ToDoubleFunction<StockOHLCV> level, double support) {
    int respectCount = 0;
    for (int i = 0; i < window.size(); i++) {
      StockOHLCV candle = window.get(i);
      double candleLevel = level.applyAsDouble(candle);
      if (bodyBelow(candle, candleLevel) && !redThenGreen(window, i)) {
        return SupportFilterResult.invalid(support, respectCount, "candle body is below support");
      }
      if (i > 0
          && closeBelow(window.get(i - 1), level.applyAsDouble(window.get(i - 1)))
          && closeBelow(candle, candleLevel)) {
        return SupportFilterResult.invalid(
            support, respectCount, "two consecutive closes below support");
      }
      if (respects(candle, candleLevel) || reclaim(window, i, level)) {
        respectCount++;
      }
    }
    if (respectCount < MIN_RESPECT_COUNT) {
      return SupportFilterResult.invalid(support, respectCount, "respect count below 3");
    }
    return SupportFilterResult.valid(support, respectCount);
  }

  static boolean respects(StockOHLCV candle, double support) {
    return lowOf(candle) <= upper(support) && closeOf(candle) > upper(support);
  }

  private static boolean reclaim(
      List<StockOHLCV> window, int index, ToDoubleFunction<StockOHLCV> level) {
    if (index == 0) {
      return false;
    }
    StockOHLCV prior = window.get(index - 1);
    StockOHLCV candle = window.get(index);
    return isRed(prior)
        && closeBelow(prior, level.applyAsDouble(prior))
        && isGreen(candle)
        && closeOf(candle) > upper(level.applyAsDouble(candle));
  }

  private static boolean seedHolds(StockOHLCV candle, double support) {
    return lower(support) <= Math.min(openOf(candle), closeOf(candle));
  }

  private static boolean redThenGreen(List<StockOHLCV> window, int index) {
    return index + 1 < window.size() && isRed(window.get(index)) && isGreen(window.get(index + 1));
  }

  private static boolean bodyBelow(StockOHLCV candle, double support) {
    return Math.max(openOf(candle), closeOf(candle)) < lower(support);
  }

  private static boolean closeBelow(StockOHLCV candle, double support) {
    return closeOf(candle) < lower(support);
  }

  static double upper(double support) {
    return support * (1.0 + THRESHOLD_PCT / 100.0);
  }

  static double lower(double support) {
    return support * (1.0 - THRESHOLD_PCT / 100.0);
  }

  private static boolean isRed(StockOHLCV candle) {
    return closeOf(candle) < openOf(candle);
  }

  private static boolean isGreen(StockOHLCV candle) {
    return closeOf(candle) > openOf(candle);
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

  private static Map<LocalDate, Double> byDate(List<TechnicalIndicator<Double>> points) {
    Map<LocalDate, Double> values = new HashMap<>();
    if (points == null) {
      return values;
    }
    for (TechnicalIndicator<Double> point : points) {
      if (point.getDate() != null && point.getValue() != null) {
        values.put(LocalDate.parse(point.getDate()), point.getValue());
      }
    }
    return values;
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
