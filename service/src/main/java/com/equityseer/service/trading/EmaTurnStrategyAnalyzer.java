package com.equityseer.service.trading;

import com.equityseer.config.MultiTimeframeStrategyConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.entity.trading.EmaTurnMatch;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.service.technical.TechnicalAnalysisService;
import com.equityseer.type.TimeFrame;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class EmaTurnStrategyAnalyzer {

  private static final int YEARLY_FETCH_COUNT = 100;
  private static final int QUARTERLY_FETCH_COUNT = 100;
  private static final double MIN_CLOSE_ABOVE_EMA5_PCT = 2.5;
  private static final double MIN_VOLUME_SMA_MULTIPLE = 1.25;

  private final StockOHLCVService stockOHLCVService;
  private final TechnicalAnalysisService technicalAnalysisService;
  private final MonthlyTurnoverFilter monthlyTurnoverFilter;

  public EmaTurnMatch evaluateYearly(
      String symbol, LocalDate signalDate, MultiTimeframeStrategyConfig config) {
    return evaluate(
        symbol, TimeFrame.YEARLY, YEARLY_FETCH_COUNT, signalDate, config, 3, this::matchesEy);
  }

  public EmaTurnMatch evaluateQuarterly(
      String symbol, LocalDate signalDate, MultiTimeframeStrategyConfig config) {
    return evaluate(
        symbol, TimeFrame.QUARTERLY, QUARTERLY_FETCH_COUNT, signalDate, config, 4, this::matchesEq);
  }

  public EmaTurnMatch evaluateMonthly(
      String symbol, LocalDate signalDate, MultiTimeframeStrategyConfig config) {
    List<StockOHLCV> monthlyCandles =
        stockOHLCVService.get(symbol, TimeFrame.MONTHLY, config.getMonthlyFetchCount(), signalDate);
    List<TechnicalIndicator<Double>> ema5 = loadEma5(symbol, monthlyCandles, config, 4);
    if (ema5 == null) {
      return EmaTurnMatch.insufficientData();
    }

    CandleWindow window = CandleWindow.from(monthlyCandles, ema5);
    boolean matched =
        matchesEm(window)
            && monthlyTurnoverFilter.hasMinimumMonthlyTurnover(symbol, monthlyCandles);
    // Current volume > 1.25 x SMA10 check is temporarily disabled.
    // boolean matched = matchesEm(window) && hasRequiredMonthlyVolume(symbol, monthlyCandles);
    return toMatch(symbol, monthlyCandles.getFirst().getDate(), window, matched);
  }

  boolean matchesEy(CandleWindow window) {
    return baseTurn(window) && window.prevEma5 < window.prevPrevEma5;
  }

  boolean matchesEq(CandleWindow window) {
    return baseTurn(window)
        && window.prevEma5 < window.prevPrevEma5
        && window.prevPrevEma5 < window.prevPrevPrevEma5;
  }

  boolean matchesEm(CandleWindow window) {
    if (!baseTurn(window)) {
      return false;
    }
    return threePrevEmaDecreasing(window)
        || prevThreeLowerLows(window)
        || (twoPrevEmaDecreasing(window) && threePrevRed(window));
  }

  private EmaTurnMatch evaluate(
      String symbol,
      TimeFrame timeFrame,
      int fetchCount,
      LocalDate signalDate,
      MultiTimeframeStrategyConfig config,
      int requiredEmaPoints,
      Predicate<CandleWindow> matcher) {
    List<StockOHLCV> candles = stockOHLCVService.get(symbol, timeFrame, fetchCount, signalDate);
    List<TechnicalIndicator<Double>> ema5 = loadEma5(symbol, candles, config, requiredEmaPoints);
    if (ema5 == null) {
      return EmaTurnMatch.insufficientData();
    }
    CandleWindow window = CandleWindow.from(candles, ema5);
    return toMatch(symbol, candles.getFirst().getDate(), window, matcher.test(window));
  }

  private List<TechnicalIndicator<Double>> loadEma5(
      String symbol,
      List<StockOHLCV> candles,
      MultiTimeframeStrategyConfig config,
      int requiredEmaPoints) {
    if (candles == null || candles.size() < requiredEmaPoints) {
      return null;
    }
    List<TechnicalIndicator<Double>> ema5 =
        technicalAnalysisService.calculateEMA(symbol, candles, config.getEma5Period());
    if (ema5 == null || ema5.size() < requiredEmaPoints) {
      return null;
    }
    return ema5;
  }

  private static EmaTurnMatch toMatch(
      String symbol, LocalDate candleDate, CandleWindow window, boolean matched) {
    return EmaTurnMatch.builder()
        .symbol(symbol)
        .candleDate(candleDate)
        .close(window.close)
        .open(window.open)
        .ema5(window.ema5)
        .prevEma5(window.prevEma5)
        .matched(matched)
        .hasSufficientData(true)
        .build();
  }

  private static boolean baseTurn(CandleWindow window) {
    if (window.ema5 <= 0.0) {
      return false;
    }
    double closeAboveEma5Pct = ((window.close - window.ema5) / window.ema5) * 100.0;
    return window.ema5 > window.prevEma5
        && window.close > window.ema5
        && closeAboveEma5Pct > MIN_CLOSE_ABOVE_EMA5_PCT
        && window.prevClose < window.prevEma5
        && window.close > window.open;
  }

  private static boolean threePrevEmaDecreasing(CandleWindow window) {
    return window.prevEma5 < window.prevPrevEma5 && window.prevPrevEma5 < window.prevPrevPrevEma5;
  }

  private static boolean twoPrevEmaDecreasing(CandleWindow window) {
    return window.prevEma5 < window.prevPrevEma5;
  }

  private static boolean prevThreeLowerLows(CandleWindow window) {
    return window.prevLow < window.prevPrevLow && window.prevPrevLow < window.prevPrevPrevLow;
  }

  boolean hasRequiredMonthlyVolume(String symbol, List<StockOHLCV> monthlyCandles) {
    Long sma10 = monthlyTurnoverFilter.volumeSma10(symbol, monthlyCandles);
    if (sma10 == null || sma10 <= 0) {
      return false;
    }
    long currentVolume = monthlyCandles.getFirst().getVolume();
    return currentVolume > sma10 * MIN_VOLUME_SMA_MULTIPLE;
  }

  private static boolean threePrevRed(CandleWindow window) {
    return window.prevClose < window.prevOpen
        && window.prevPrevClose < window.prevPrevOpen
        && window.prevPrevPrevClose < window.prevPrevPrevOpen;
  }

  record CandleWindow(
      double open,
      double close,
      double prevOpen,
      double prevClose,
      double prevPrevOpen,
      double prevPrevClose,
      double prevPrevPrevOpen,
      double prevPrevPrevClose,
      double prevLow,
      double prevPrevLow,
      double prevPrevPrevLow,
      double ema5,
      double prevEma5,
      double prevPrevEma5,
      double prevPrevPrevEma5) {

    static CandleWindow from(List<StockOHLCV> candles, List<TechnicalIndicator<Double>> ema5) {
      StockOHLCV current = candles.get(0);
      StockOHLCV prev = candles.get(1);
      StockOHLCV prevPrev = candles.size() > 2 ? candles.get(2) : prev;
      StockOHLCV prevPrevPrev = candles.size() > 3 ? candles.get(3) : prevPrev;
      return new CandleWindow(
          value(current.getOpen()),
          value(current.getClose()),
          value(prev.getOpen()),
          value(prev.getClose()),
          value(prevPrev.getOpen()),
          value(prevPrev.getClose()),
          value(prevPrevPrev.getOpen()),
          value(prevPrevPrev.getClose()),
          value(prev.getLow()),
          value(prevPrev.getLow()),
          value(prevPrevPrev.getLow()),
          emaValue(ema5, 0),
          emaValue(ema5, 1),
          emaValue(ema5, 2),
          ema5.size() > 3 ? emaValue(ema5, 3) : 0.0);
    }

    private static double value(BigDecimal number) {
      return number.doubleValue();
    }

    private static double emaValue(List<TechnicalIndicator<Double>> ema5, int index) {
      Double value = ema5.get(index).getValue();
      return value != null ? value : 0.0;
    }
  }
}
