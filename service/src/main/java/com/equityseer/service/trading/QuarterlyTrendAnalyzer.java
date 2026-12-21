package com.equityseer.service.trading;

import com.equityseer.config.MultiTimeframeStrategyConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.entity.trading.QuarterlyTrendResult;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.service.technical.TechnicalAnalysisService;
import com.equityseer.type.TimeFrame;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class QuarterlyTrendAnalyzer {

  private final StockOHLCVService stockOHLCVService;
  private final TechnicalAnalysisService technicalAnalysisService;

  /**
   * Analyze quarterly trend for a given date using completed quarterly candles.
   *
   * @param symbol Stock symbol
   * @param signalDate The monthly signal date
   * @param config Strategy configuration
   * @return QuarterlyTrendResult with analysis data
   */
  public QuarterlyTrendResult analyzeQuarterlyTrend(
      String symbol, LocalDate signalDate, MultiTimeframeStrategyConfig config) {

    // Get completed quarterly data up to the signal date
    // We need at least 2 completed quarterly candles for slope calculation
    List<StockOHLCV> quarterlyData =
        stockOHLCVService.get(symbol, TimeFrame.QUARTERLY, 100, signalDate);

    if (quarterlyData == null || quarterlyData.size() < 2) {
      log.debug(
          "Insufficient quarterly data for {}: {}",
          symbol,
          quarterlyData != null ? quarterlyData.size() : 0);
      return QuarterlyTrendResult.insufficientData();
    }

    // Index 0 is the latest completed quarterly candle
    StockOHLCV currentQuarter = quarterlyData.get(0);

    double currentClose = currentQuarter.getClose().doubleValue();

    // Calculate EMAs
    List<TechnicalIndicator<Double>> ema5 =
        technicalAnalysisService.calculateEMA(symbol, quarterlyData, config.getEma5Period());
    List<TechnicalIndicator<Double>> ema20 =
        technicalAnalysisService.calculateEMA(symbol, quarterlyData, config.getEma20Period());

    // Calculate ADX
    List<TechnicalIndicator<Double>> adx =
        technicalAnalysisService.calculateADX(symbol, quarterlyData, config.getAdxPeriod());

    if (ema5 == null
        || ema5.size() < 2
        || ema20 == null
        || ema20.size() < 1
        || adx == null
        || adx.isEmpty()) {
      log.debug("Insufficient indicator data for {}", symbol);
      return QuarterlyTrendResult.insufficientData();
    }

    double currentEma5 = ema5.get(0).getValue();
    double previousEma5 = ema5.get(1).getValue();
    double currentEma20 = ema20.get(0).getValue();
    double currentAdx = adx.get(0).getValue();

    // Calculate EMA 5 slope
    double emaSlope = calculateEmaSlope(currentEma5, previousEma5);

    // Evaluate each quarterly condition independently so filters can be toggled
    boolean closeAboveEma5 = currentClose > currentEma5;
    boolean ema5AboveEma20 = currentEma5 > currentEma20;
    boolean emaSlopePositive = emaSlope > config.getQuarterlyEmaSlopeThreshold();
    boolean adxAboveThreshold = currentAdx > config.getQuarterlyAdxThreshold();

    boolean isBullish =
        passes(config.isQuarterlyRequireCloseAboveEma5(), closeAboveEma5)
            && passes(config.isQuarterlyRequireEma5AboveEma20(), ema5AboveEma20)
            && passes(config.isQuarterlyRequirePositiveSlope(), emaSlopePositive)
            && passes(config.isQuarterlyRequireAdx(), adxAboveThreshold);

    return QuarterlyTrendResult.builder()
        .symbol(symbol)
        .signalDate(signalDate)
        .quarter(currentQuarter.getDate())
        .close(currentClose)
        .currentEma5(currentEma5)
        .currentEma20(currentEma20)
        .emaSlope(emaSlope)
        .currentAdx(currentAdx)
        .closeAboveEma5(closeAboveEma5)
        .ema5AboveEma20(ema5AboveEma20)
        .emaSlopePositive(emaSlopePositive)
        .adxAboveThreshold(adxAboveThreshold)
        .isBullish(isBullish)
        .hasSufficientData(true)
        .build();
  }

  private static boolean passes(boolean required, boolean condition) {
    return !required || condition;
  }

  /**
   * Calculate EMA slope as percentage change.
   *
   * @param currentEma Current EMA value
   * @param previousEma Previous EMA value
   * @return EMA slope percentage
   */
  private double calculateEmaSlope(double currentEma, double previousEma) {
    if (previousEma == 0) {
      return 0.0;
    }
    return ((currentEma - previousEma) / previousEma) * 100.0;
  }
}
