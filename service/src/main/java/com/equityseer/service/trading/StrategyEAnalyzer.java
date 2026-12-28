package com.equityseer.service.trading;

import com.equityseer.config.MultiTimeframeStrategyConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.entity.trading.StrategyEMatch;
import com.equityseer.modal.ResistanceLevel;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.service.technical.ResistanceService;
import com.equityseer.service.technical.TechnicalAnalysisService;
import com.equityseer.type.TimeFrame;
import com.equityseer.util.CompletedCandleSelector;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class StrategyEAnalyzer {

  private static final int REQUIRED_EMA_POINTS = 3;
  private static final int HORIZONTAL_LOOKBACK = 60;
  private static final double SUPPORT_TOUCH_RATIO = 0.01;
  private static final int WEEKLY_FETCH_COUNT = 40;
  static final String WEEKLY_CONFIRMED = "CONFIRMED";
  static final String WEEKLY_REJECTED = "REJECTED";
  static final String WEEKLY_PENDING = "PENDING";

  private final StockOHLCVService stockOHLCVService;
  private final TechnicalAnalysisService technicalAnalysisService;
  private final MonthlyTurnoverFilter monthlyTurnoverFilter;
  private final ResistanceService resistanceService;

  /**
   * Strategy E: monthly liquidity, EMA5 reclaim, and EMA5 turn, plus one extra support.
   *
   * <p>Extra support is any one of: EMA5 crossing above EMA20; EMA50, SMA100 or SMA200 support
   * after price tests that average from above; horizontal support in the last 60 candles; or a
   * volume increase. Horizontal support means the decline stopped, or the candle reached the
   * strongest prior resistance and closed back above it.
   */
  public StrategyEMatch evaluate(
      String symbol, LocalDate signalDate, MultiTimeframeStrategyConfig config) {
    List<StockOHLCV> monthlyCandles =
        stockOHLCVService.get(symbol, TimeFrame.MONTHLY, config.getMonthlyFetchCount(), signalDate);
    List<TechnicalIndicator<Double>> ema5 = loadIndicator(symbol, monthlyCandles, config, true, 5);
    if (ema5 == null) {
      return StrategyEMatch.insufficientData();
    }

    StockOHLCV current = monthlyCandles.get(0);
    StockOHLCV previous = monthlyCandles.get(1);
    double close = value(current.getClose());
    double open = value(current.getOpen());
    double prevClose = value(previous.getClose());
    double curEma5 = emaValue(ema5, 0);
    double prevEma5 = emaValue(ema5, 1);
    double prevPrevEma5 = emaValue(ema5, 2);
    String supports = additionalSupports(symbol, monthlyCandles, config);
    boolean matched =
        matches(close, prevClose, curEma5, prevEma5, prevPrevEma5)
            && monthlyTurnoverFilter.hasMinimumMonthlyTurnover(symbol, monthlyCandles)
            && !supports.isEmpty();

    return StrategyEMatch.builder()
        .symbol(symbol)
        .candleDate(current.getDate())
        .close(close)
        .open(open)
        .prevClose(prevClose)
        .ema5(curEma5)
        .prevEma5(prevEma5)
        .prevPrevEma5(prevPrevEma5)
        .supports(supports)
        .supportPrice(supportPrice(symbol, monthlyCandles, config, supports))
        .confidence(confidence(close, open, curEma5, supports))
        .matched(matched)
        .hasSufficientData(true)
        .build();
  }

  /**
   * Confirms a monthly Strategy E match with the first completed week of the next month.
   *
   * <p>The week confirms when its close is above weekly EMA5, weekly EMA5 is rising, and the week
   * holds the monthly support price.
   */
  public void confirmWeekly(
      StrategyEMatch match, LocalDate monthlySignalDate, MultiTimeframeStrategyConfig config) {
    if (match == null || !match.isMatched()) {
      return;
    }
    LocalDate weekEnd = CompletedCandleSelector.firstConfirmationWeekEnd(monthlySignalDate);
    if (weekEnd.isAfter(LocalDate.now())) {
      match.setWeeklyStatus(WEEKLY_PENDING);
      return;
    }
    List<StockOHLCV> weeklyCandles =
        stockOHLCVService.get(match.getSymbol(), TimeFrame.WEEKLY, WEEKLY_FETCH_COUNT, weekEnd);
    List<TechnicalIndicator<Double>> weeklyEma5 =
        loadIndicator(match.getSymbol(), weeklyCandles, config, true, 5);
    if (weeklyCandles == null
        || weeklyCandles.isEmpty()
        || weeklyEma5 == null
        || weeklyEma5.size() < 2) {
      match.setWeeklyStatus(WEEKLY_REJECTED);
      return;
    }
    StockOHLCV week = weeklyCandles.get(0);
    if (!weekEnd.minusDays(6).equals(week.getDate())) {
      match.setWeeklyStatus(WEEKLY_REJECTED);
      return;
    }
    double weeklyClose = value(week.getClose());
    double weeklyLow = value(week.getLow());
    double weeklyEma5Value = emaValue(weeklyEma5, 0);
    double weeklyPrevEma5 = emaValue(weeklyEma5, 1);
    match.setWeeklyDate(week.getDate());
    match.setWeeklyClose(weeklyClose);
    match.setWeeklyLow(weeklyLow);
    match.setWeeklyEma5(weeklyEma5Value);
    match.setWeeklyPrevEma5(weeklyPrevEma5);
    boolean confirmed =
        weeklyConfirms(
            weeklyClose, weeklyLow, weeklyEma5Value, weeklyPrevEma5, match.getSupportPrice());
    match.setWeeklyStatus(confirmed ? WEEKLY_CONFIRMED : WEEKLY_REJECTED);
  }

  boolean weeklyConfirms(
      double weeklyClose,
      double weeklyLow,
      double weeklyEma5,
      double weeklyPrevEma5,
      double supportPrice) {
    boolean closeAboveEma = weeklyClose > weeklyEma5;
    boolean emaRising = weeklyEma5 > weeklyPrevEma5;
    boolean supportHeld =
        supportPrice <= 0
            || (weeklyClose > supportPrice
                && weeklyLow >= supportPrice * (1.0 - SUPPORT_TOUCH_RATIO));
    return closeAboveEma && emaRising && supportHeld;
  }

  double supportPrice(
      String symbol,
      List<StockOHLCV> candles,
      MultiTimeframeStrategyConfig config,
      String supports) {
    double price = 0;
    String confirmed = supports == null ? "" : supports;
    if (confirmed.contains("MA_SUPPORT")) {
      price = Math.max(price, movingAverageSupportPrice(symbol, candles, config));
    }
    if (confirmed.contains("HORIZONTAL_SUPPORT")) {
      price = Math.max(price, horizontalSupportPrice(symbol, candles));
    }
    return price;
  }

  int confidence(double close, double open, double ema5, String supports) {
    int score = 0;
    String confirmed = supports == null ? "" : supports;
    if (confirmed.contains("EMA5xEMA20")) {
      score += 25;
    }
    if (confirmed.contains("MA_SUPPORT")) {
      score += 25;
    }
    if (confirmed.contains("HORIZONTAL_SUPPORT")) {
      score += 20;
    }
    if (confirmed.contains("INCREASING_VOLUME")) {
      score += 15;
    }
    if (ema5 > 0 && ((close - ema5) / ema5) * 100.0 > 2.5) {
      score += 10;
    }
    if (close > open) {
      score += 5;
    }
    return Math.min(score, 100);
  }

  boolean matches(
      double close, double prevClose, double ema5, double prevEma5, double prevPrevEma5) {
    boolean reclaimedEma5 = prevClose < prevEma5 && close > ema5;
    boolean emaTurnedUp = prevEma5 < prevPrevEma5 && ema5 > prevEma5;
    return reclaimedEma5 && emaTurnedUp;
  }

  String additionalSupports(
      String symbol, List<StockOHLCV> candles, MultiTimeframeStrategyConfig config) {
    List<String> supports = new ArrayList<>();
    if (hasEma5CrossEma20(symbol, candles, config)) {
      supports.add("EMA5xEMA20");
    }
    if (hasMovingAverageSupport(symbol, candles, config)) {
      supports.add("MA_SUPPORT");
    }
    if (hasHorizontalSupport(symbol, candles)) {
      supports.add("HORIZONTAL_SUPPORT");
    }
    if (hasIncreasingVolume(candles)) {
      supports.add("INCREASING_VOLUME");
    }
    return String.join(",", supports);
  }

  boolean hasEma5CrossEma20(
      String symbol, List<StockOHLCV> candles, MultiTimeframeStrategyConfig config) {
    List<TechnicalIndicator<Double>> ema5 = loadIndicator(symbol, candles, config, true, 5);
    List<TechnicalIndicator<Double>> ema20 = loadIndicator(symbol, candles, config, true, 20);
    if (ema5 == null || ema20 == null || ema5.size() < 2 || ema20.size() < 2) {
      return false;
    }
    return emaValue(ema5, 1) <= emaValue(ema20, 1) && emaValue(ema5, 0) > emaValue(ema20, 0);
  }

  boolean hasMovingAverageSupport(
      String symbol, List<StockOHLCV> candles, MultiTimeframeStrategyConfig config) {
    return levelSupports(candles, loadIndicator(symbol, candles, config, true, 50))
        || levelSupports(candles, loadIndicator(symbol, candles, config, false, 100))
        || levelSupports(candles, loadIndicator(symbol, candles, config, false, 200));
  }

  boolean hasIncreasingVolume(List<StockOHLCV> candles) {
    if (candles == null || candles.size() < 2) {
      return false;
    }
    long currentVolume = candles.get(0).getVolume();
    long previousVolume = candles.get(1).getVolume();
    if (currentVolume > 2 * previousVolume) {
      return true;
    }
    if (candles.size() < 3) {
      return false;
    }
    long previousPreviousVolume = candles.get(2).getVolume();
    return currentVolume > previousVolume && previousVolume > previousPreviousVolume;
  }

  double movingAverageSupportPrice(
      String symbol, List<StockOHLCV> candles, MultiTimeframeStrategyConfig config) {
    double price = 0;
    price =
        Math.max(price, touchedLevel(candles, loadIndicator(symbol, candles, config, true, 50)));
    price =
        Math.max(price, touchedLevel(candles, loadIndicator(symbol, candles, config, false, 100)));
    price =
        Math.max(price, touchedLevel(candles, loadIndicator(symbol, candles, config, false, 200)));
    return price;
  }

  private double touchedLevel(List<StockOHLCV> candles, List<TechnicalIndicator<Double>> level) {
    if (!levelSupports(candles, level)) {
      return 0;
    }
    return emaValue(level, 0);
  }

  double horizontalSupportPrice(String symbol, List<StockOHLCV> candles) {
    if (touchingFlippedResistance(symbol, candles)) {
      return flippedResistancePrice(symbol, candles);
    }
    if (fallingStopped(candles)) {
      return value(candles.get(1).getLow());
    }
    return 0;
  }

  private double flippedResistancePrice(String symbol, List<StockOHLCV> candles) {
    int windowEnd = Math.min(candles.size(), HORIZONTAL_LOOKBACK);
    List<StockOHLCV> priorCandles = candles.subList(1, windowEnd);
    ResistanceLevel support =
        strongestResistanceBelow(
            resistanceService.findAllResistances(symbol, priorCandles, HORIZONTAL_LOOKBACK),
            value(candles.get(1).getClose()));
    return support == null ? 0 : support.price();
  }

  boolean hasHorizontalSupport(String symbol, List<StockOHLCV> candles) {
    return fallingStopped(candles) || touchingFlippedResistance(symbol, candles);
  }

  boolean fallingStopped(List<StockOHLCV> candles) {
    if (candles == null || candles.size() < 3) {
      return false;
    }
    double currentLow = value(candles.get(0).getLow());
    double previousLow = value(candles.get(1).getLow());
    double previousPreviousLow = value(candles.get(2).getLow());
    double currentClose = value(candles.get(0).getClose());
    double previousClose = value(candles.get(1).getClose());
    return previousLow < previousPreviousLow
        && currentLow >= previousLow
        && currentClose > previousClose;
  }

  boolean touchingFlippedResistance(String symbol, List<StockOHLCV> candles) {
    if (candles == null || candles.size() < 3) {
      return false;
    }
    int windowEnd = Math.min(candles.size(), HORIZONTAL_LOOKBACK);
    List<StockOHLCV> priorCandles = candles.subList(1, windowEnd);
    StockOHLCV current = candles.get(0);
    StockOHLCV previous = candles.get(1);
    double previousClose = value(previous.getClose());
    ResistanceLevel support =
        strongestResistanceBelow(
            resistanceService.findAllResistances(symbol, priorCandles, HORIZONTAL_LOOKBACK),
            previousClose);
    if (support == null) {
      return false;
    }
    double currentLow = value(current.getLow());
    double currentClose = value(current.getClose());
    return currentLow <= support.price() * (1.0 + SUPPORT_TOUCH_RATIO)
        && currentClose > support.price();
  }

  private static ResistanceLevel strongestResistanceBelow(
      List<ResistanceLevel> levels, double previousClose) {
    ResistanceLevel strongest = null;
    for (ResistanceLevel level : levels) {
      if (level.price() > previousClose) {
        continue;
      }
      if (strongest == null || isStrongerSupport(level, strongest)) {
        strongest = level;
      }
    }
    return strongest;
  }

  private static boolean isStrongerSupport(ResistanceLevel candidate, ResistanceLevel current) {
    if (candidate.touchCount() != current.touchCount()) {
      return candidate.touchCount() > current.touchCount();
    }
    return candidate.price() > current.price();
  }

  boolean levelSupports(List<StockOHLCV> candles, List<TechnicalIndicator<Double>> level) {
    if (candles == null || candles.size() < 2 || level == null || level.size() < 2) {
      return false;
    }
    StockOHLCV current = candles.get(0);
    StockOHLCV previous = candles.get(1);
    double curLevel = emaValue(level, 0);
    double prevLevel = emaValue(level, 1);
    if (curLevel <= 0 || prevLevel <= 0) {
      return false;
    }
    boolean approachedFromAbove = value(previous.getClose()) > prevLevel;
    boolean touchedAverage = value(current.getLow()) <= curLevel;
    boolean closedBackAbove = value(current.getClose()) > curLevel;
    return approachedFromAbove && touchedAverage && closedBackAbove;
  }

  private List<TechnicalIndicator<Double>> loadIndicator(
      String symbol,
      List<StockOHLCV> candles,
      MultiTimeframeStrategyConfig config,
      boolean ema,
      int period) {
    int required = period == 5 ? REQUIRED_EMA_POINTS : 2;
    if (candles == null || candles.size() < required) {
      return null;
    }
    int resolvedPeriod = resolvePeriod(config, period);
    List<TechnicalIndicator<Double>> values =
        ema
            ? technicalAnalysisService.calculateEMA(symbol, candles, resolvedPeriod)
            : technicalAnalysisService.calculatePriceSMA(symbol, candles, resolvedPeriod);
    if (values == null || values.size() < required) {
      return null;
    }
    return values;
  }

  private static int resolvePeriod(MultiTimeframeStrategyConfig config, int period) {
    return switch (period) {
      case 5 -> config.getEma5Period();
      case 20 -> config.getEma20Period();
      case 50 -> config.getEma50Period();
      case 100 -> config.getSma100Period();
      default -> config.getSma200Period();
    };
  }

  private static double value(BigDecimal number) {
    return number.doubleValue();
  }

  private static double emaValue(List<TechnicalIndicator<Double>> values, int index) {
    Double value = values.get(index).getValue();
    return value != null ? value : 0.0;
  }
}
