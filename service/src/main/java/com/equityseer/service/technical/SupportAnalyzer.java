package com.equityseer.service.technical;

import com.equityseer.entity.stock.StockOHLCV;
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
 * that sit below the lowest body of those 4 candles (the minimum of their opens and closes). The
 * support line is the highest of those lows; the touch limit is the line plus 1.7%. Over the last
 * 20 candles, starting from the first candle that closes above the line, a candle respects the
 * support when it closes above the line and either opened at or above the line with its low at or
 * below the touch limit, or follows a red candle that opened above the line and closed below it. A
 * candle that opens below the line and closes above it is a breakout, not a respect. Any close
 * below the line invalidates the support unless that candle is red and the next candle is green and
 * closes back above the line. Every respecting candle counts, adjacent or not, and a valid support
 * needs at least 3 respects.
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

  private final StockOHLCVService stockOHLCVService;
  private final TechnicalAnalysisService technicalAnalysisService;

  /** Horizontal support on {@code timeFrame} candles completed by {@code asOf}. */
  public SupportFilterResult horizontalSupport(String symbol, TimeFrame timeFrame, LocalDate asOf) {
    LocalDate end = CompletedCandleSelector.completedEnd(timeFrame, asOf);
    log.debug("{} horizontal {} as of {} uses candles up to {}", symbol, timeFrame, asOf, end);
    int count = HORIZONTAL_LOOKBACK + HORIZONTAL_MAX_STEP_BACK + 1;
    return horizontalSupport(stockOHLCVService.get(symbol, timeFrame, count, end));
  }

  /**
   * Horizontal support from completed candles of any single timeframe, in any order. When the
   * latest window has no valid support, steps back one candle at a time, up to 20 times, and
   * returns the first valid support that the candles after its window have not broken. Returns the
   * latest window's result when no earlier window qualifies.
   */
  public SupportFilterResult horizontalSupport(List<StockOHLCV> candles) {
    List<StockOHLCV> ordered = chronological(candles);
    String symbol = ordered.isEmpty() ? "" : ordered.get(0).getSymbol();
    SupportFilterResult newest = null;
    for (int step = 0; step <= HORIZONTAL_MAX_STEP_BACK; step++) {
      int end = ordered.size() - step;
      if (step > 0 && end < HORIZONTAL_SEED_CANDLES) {
        break;
      }
      SupportFilterResult result =
          evaluateHorizontal(symbol, latest(ordered.subList(0, end), HORIZONTAL_LOOKBACK));
      if (result.valid()
          && holdsAfter(symbol, ordered.subList(end, ordered.size()), result.support())) {
        log.debug("{} horizontal result, stepped back {}: {}", symbol, step, result);
        return result;
      }
      newest = newest == null ? result : newest;
    }
    log.debug("{} horizontal result: {}", symbol, newest);
    return newest;
  }

  /** Horizontal support on the latest 20 candles only, without stepping back. */
  SupportFilterResult horizontalSupportInWindow(List<StockOHLCV> candles) {
    List<StockOHLCV> window = latest(chronological(candles), HORIZONTAL_LOOKBACK);
    return evaluateHorizontal(window.isEmpty() ? "" : window.get(0).getSymbol(), window);
  }

  private static boolean holdsAfter(String symbol, List<StockOHLCV> later, double line) {
    for (int i = 0; i < later.size(); i++) {
      if (closeOf(later.get(i)) < line && !recoveredAbove(later, i, line)) {
        log.debug(
            "{} support {} broken later by close {} on {}",
            symbol,
            price(line),
            price(closeOf(later.get(i))),
            dateOf(later, i));
        return false;
      }
    }
    return true;
  }

  private static SupportFilterResult evaluateHorizontal(String symbol, List<StockOHLCV> window) {
    List<StockOHLCV> seed = latest(window, HORIZONTAL_SEED_CANDLES);
    double lowestBody = lowestBody(seed);
    List<Double> seedLows = lowsBelow(seed, lowestBody);
    logSeed(symbol, window, seed, lowestBody, seedLows);
    if (seedLows.isEmpty()) {
      return SupportFilterResult.invalid(0.0, 0, "no low below lowest body in last 4");
    }
    double line = seedLows.get(0);
    double touchLimit = line * (1.0 + HORIZONTAL_TOUCH_PCT / 100.0);
    int start = firstCloseAbove(window, line);
    log.debug(
        "{} support={} threshold={} zone={} scoringFrom={}",
        symbol,
        price(line),
        price(line),
        price(touchLimit),
        start < 0 ? "none" : window.get(start).getDate());
    if (start < 0) {
      return SupportFilterResult.invalid(line, 0, "no close above support");
    }
    List<StockOHLCV> scored = window.subList(start, window.size());
    for (int i = 0; i < scored.size(); i++) {
      if (closeOf(scored.get(i)) < line && !recoveredAbove(scored, i, line)) {
        log.debug(
            "{} broken by close {} on {}",
            symbol,
            price(closeOf(scored.get(i))),
            dateOf(scored, i));
        return SupportFilterResult.invalid(line, 0, "close below support");
      }
    }
    List<Integer> touches = touchIndices(scored, line, touchLimit);
    if (log.isDebugEnabled()) {
      log.debug("{} touches: {}", symbol, describeTouches(scored, touches));
    }
    int respectCount = touches.size();
    if (respectCount < MIN_RESPECT_COUNT) {
      return SupportFilterResult.invalid(line, respectCount, "respect count below 3");
    }
    return SupportFilterResult.valid(line, respectCount);
  }

  private static void logSeed(
      String symbol,
      List<StockOHLCV> window,
      List<StockOHLCV> seed,
      double lowestBody,
      List<Double> seedLows) {
    if (!log.isDebugEnabled() || window.isEmpty()) {
      return;
    }
    log.debug(
        "{} horizontal window {}..{} seed {}..{} lowestBody={} lowsBelowBody={}",
        symbol,
        dateOf(window, 0),
        dateOf(window, window.size() - 1),
        dateOf(seed, 0),
        dateOf(seed, seed.size() - 1),
        price(lowestBody),
        seedLows.stream().map(SupportAnalyzer::price).toList());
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

  private static double lowestBody(List<StockOHLCV> seed) {
    double lowestBody = Double.MAX_VALUE;
    for (StockOHLCV candle : seed) {
      lowestBody = Math.min(lowestBody, Math.min(openOf(candle), closeOf(candle)));
    }
    return lowestBody;
  }

  private static List<Double> lowsBelow(List<StockOHLCV> seed, double lowestBody) {
    List<Double> lows = new ArrayList<>();
    for (StockOHLCV candle : seed) {
      if (lowOf(candle) < lowestBody) {
        lows.add(lowOf(candle));
      }
    }
    lows.sort(Comparator.reverseOrder());
    return lows;
  }

  private static int firstCloseAbove(List<StockOHLCV> window, double line) {
    for (int i = 0; i < window.size(); i++) {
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
