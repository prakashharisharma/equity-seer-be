package com.equityseer.service.trading;

import com.equityseer.config.MultiTimeframeStrategyConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.entity.trading.MonthlyEntryResult;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.service.technical.TechnicalAnalysisService;
import com.equityseer.type.MonthlyEntryStrategy;
import com.equityseer.type.TimeFrame;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class MonthlyEntryAnalyzer {

  private final StockOHLCVService stockOHLCVService;
  private final TechnicalAnalysisService technicalAnalysisService;

  /**
   * Analyze monthly entry signals for a given date.
   *
   * @param symbol Stock symbol
   * @param signalDate The monthly signal date
   * @param config Strategy configuration
   * @return MonthlyEntryResult with analysis data
   */
  public MonthlyEntryResult analyzeMonthlyEntry(
      String symbol, LocalDate signalDate, MultiTimeframeStrategyConfig config) {

    List<StockOHLCV> monthlyData =
        stockOHLCVService.get(symbol, TimeFrame.MONTHLY, config.getMonthlyFetchCount(), signalDate);
    if (monthlyData == null || monthlyData.size() < 2) {
      return MonthlyEntryResult.insufficientData();
    }

    MonthlyIndicators indicators = loadIndicators(symbol, monthlyData, config);
    if (indicators == null) {
      return MonthlyEntryResult.insufficientData();
    }

    StockOHLCV currentMonth = monthlyData.get(0);
    StockOHLCV previousMonth = monthlyData.get(1);
    double curClose = currentMonth.getClose().doubleValue();
    double curOpen = currentMonth.getOpen().doubleValue();
    double prevClose = previousMonth.getClose().doubleValue();
    double prevOpen = previousMonth.getOpen().doubleValue();
    double emaSlope = calculateEmaSlope(indicators.curEma5, indicators.prevEma5);
    boolean isGreenCandle = curClose > curOpen;

    Set<MonthlyEntryStrategy> triggeredStrategies =
        evaluateStrategies(
            indicators, curClose, curOpen, prevClose, prevOpen, emaSlope, isGreenCandle, config);

    return MonthlyEntryResult.builder()
        .symbol(symbol)
        .signalDate(signalDate)
        .month(currentMonth.getDate())
        .curClose(curClose)
        .curOpen(curOpen)
        .prevClose(prevClose)
        .prevOpen(prevOpen)
        .curEma5(indicators.curEma5)
        .curEma20(indicators.curEma20)
        .prevEma5(indicators.prevEma5)
        .prevEma20(indicators.prevEma20)
        .emaSlope(emaSlope)
        .isGreenCandle(isGreenCandle)
        .triggeredStrategies(triggeredStrategies)
        .hasEntrySignal(!triggeredStrategies.isEmpty())
        .hasSufficientData(true)
        .build();
  }

  private MonthlyIndicators loadIndicators(
      String symbol, List<StockOHLCV> monthlyData, MultiTimeframeStrategyConfig config) {
    List<TechnicalIndicator<Double>> ema5 =
        technicalAnalysisService.calculateEMA(symbol, monthlyData, config.getEma5Period());
    List<TechnicalIndicator<Double>> ema20 =
        technicalAnalysisService.calculateEMA(symbol, monthlyData, config.getEma20Period());
    if (ema5 == null || ema5.size() < 2 || ema20 == null || ema20.size() < 2) {
      return null;
    }
    return new MonthlyIndicators(
        valueAt(ema5, 0),
        valueAt(ema5, 1),
        valueAt(ema20, 0),
        valueAt(ema20, 1),
        pair(technicalAnalysisService.calculateEMA(symbol, monthlyData, config.getEma50Period())),
        pair(
            technicalAnalysisService.calculatePriceSMA(
                symbol, monthlyData, config.getSma100Period())),
        pair(
            technicalAnalysisService.calculatePriceSMA(
                symbol, monthlyData, config.getSma200Period())));
  }

  Set<MonthlyEntryStrategy> evaluateStrategies(
      MonthlyIndicators indicators,
      double curClose,
      double curOpen,
      double prevClose,
      double prevOpen,
      double emaSlope,
      boolean isGreenCandle,
      MultiTimeframeStrategyConfig config) {
    Set<MonthlyEntryStrategy> strategies = new HashSet<>();
    if (evaluateStrategyA(indicators, curClose, emaSlope, isGreenCandle, config)) {
      strategies.add(MonthlyEntryStrategy.EMA_BULLISH_CROSSOVER);
    }
    if (evaluateStrategyB(indicators, prevClose, prevOpen, curClose, curOpen, emaSlope, config)) {
      strategies.add(MonthlyEntryStrategy.BULLISH_REVERSAL);
    }
    if (evaluateStrategyC(indicators, prevClose, curClose, curOpen, emaSlope, config)) {
      strategies.add(MonthlyEntryStrategy.BULLISH_CONTINUATION);
    }
    return strategies;
  }

  /**
   * Strategy A: EMA 5 crosses above EMA 20.
   *
   * <p>Conditions: previous EMA 5 &lt;= previous EMA 20, current EMA 5 &gt; current EMA 20, and
   * current close &gt; current EMA 5.
   */
  boolean evaluateStrategyA(
      MonthlyIndicators indicators,
      double curClose,
      double emaSlope,
      boolean isGreenCandle,
      MultiTimeframeStrategyConfig config) {
    boolean crossed =
        indicators.prevEma5 <= indicators.prevEma20 && indicators.curEma5 > indicators.curEma20;
    if (!crossed || curClose <= indicators.curEma5) {
      return false;
    }
    if (config.isRequireGreenCandleForCrossover() && !isGreenCandle) {
      return false;
    }
    return !config.isRequireEmaSlopePositiveForCrossover() || emaSlope > 0;
  }

  /**
   * Strategy B: bullish reclaim after a red monthly candle.
   *
   * <p>Conditions: previous candle is red, current candle is green, current close &gt; EMA 5, and
   * price reclaims at least one of EMA 20, EMA 50, SMA 100 or SMA 200.
   */
  boolean evaluateStrategyB(
      MonthlyIndicators indicators,
      double prevClose,
      double prevOpen,
      double curClose,
      double curOpen,
      double emaSlope,
      MultiTimeframeStrategyConfig config) {
    boolean reversal = prevClose < prevOpen && curClose > curOpen && curClose > indicators.curEma5;
    if (!reversal || !reclaimedAnyLevel(indicators, prevClose, curClose)) {
      return false;
    }
    return !config.isRequireEmaSlopePositiveForReversal() || emaSlope > 0;
  }

  /**
   * Strategy C: Monthly Bullish Continuation.
   *
   * <p>Conditions: previous EMA 5 &gt; previous EMA 20, previous close &lt; previous EMA 5, current
   * candle is green, and current close &gt; current EMA 5.
   */
  boolean evaluateStrategyC(
      MonthlyIndicators indicators,
      double prevClose,
      double curClose,
      double curOpen,
      double emaSlope,
      MultiTimeframeStrategyConfig config) {
    boolean continuation =
        indicators.prevEma5 > indicators.prevEma20
            && prevClose < indicators.prevEma5
            && curClose > curOpen
            && curClose > indicators.curEma5;
    if (!continuation) {
      return false;
    }
    return !config.isRequireEmaSlopePositiveForContinuation() || emaSlope > 0;
  }

  private static boolean reclaimedAnyLevel(
      MonthlyIndicators indicators, double prevClose, double curClose) {
    return reclaimed(prevClose, indicators.prevEma20, curClose, indicators.curEma20)
        || reclaimedLevel(prevClose, indicators.ema50, curClose)
        || reclaimedLevel(prevClose, indicators.sma100, curClose)
        || reclaimedLevel(prevClose, indicators.sma200, curClose);
  }

  private static boolean reclaimedLevel(double prevClose, IndicatorPair level, double curClose) {
    return level != null && reclaimed(prevClose, level.previous, curClose, level.current);
  }

  private static boolean reclaimed(
      double prevClose, double prevLevel, double curClose, double curLevel) {
    return prevLevel > 0 && curLevel > 0 && prevClose < prevLevel && curClose > curLevel;
  }

  private static IndicatorPair pair(List<TechnicalIndicator<Double>> values) {
    if (values == null || values.size() < 2) {
      return null;
    }
    return new IndicatorPair(valueAt(values, 0), valueAt(values, 1));
  }

  private static double valueAt(List<TechnicalIndicator<Double>> values, int index) {
    Double value = values.get(index).getValue();
    return value != null ? value : 0.0;
  }

  private double calculateEmaSlope(double currentEma, double previousEma) {
    if (previousEma == 0) {
      return 0.0;
    }
    return ((currentEma - previousEma) / previousEma) * 100.0;
  }

  record IndicatorPair(double current, double previous) {}

  record MonthlyIndicators(
      double curEma5,
      double prevEma5,
      double curEma20,
      double prevEma20,
      IndicatorPair ema50,
      IndicatorPair sma100,
      IndicatorPair sma200) {}
}
