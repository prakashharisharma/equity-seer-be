package com.equityseer.service.trading;

import com.equityseer.config.MultiTimeframeStrategyConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.entity.trading.YearlyTrendResult;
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
public class YearlyTrendAnalyzer {

  private final StockOHLCVService stockOHLCVService;
  private final TechnicalAnalysisService technicalAnalysisService;

  /**
   * Analyze yearly trend for a given date using completed yearly candles.
   *
   * @param symbol Stock symbol
   * @param signalDate The monthly signal date
   * @param config Strategy configuration
   * @return YearlyTrendResult with analysis data
   */
  public YearlyTrendResult analyzeYearlyTrend(
      String symbol, LocalDate signalDate, MultiTimeframeStrategyConfig config) {

    // Get completed yearly data up to the signal date
    // We need at least 2 completed yearly candles for slope calculation
    List<StockOHLCV> yearlyData = stockOHLCVService.get(symbol, TimeFrame.YEARLY, 100, signalDate);

    if (yearlyData == null || yearlyData.size() < 2) {
      log.debug(
          "Insufficient yearly data for {}: {}",
          symbol,
          yearlyData != null ? yearlyData.size() : 0);
      return YearlyTrendResult.insufficientData();
    }

    // Index 0 is the latest completed yearly candle
    StockOHLCV currentYear = yearlyData.get(0);

    double currentClose = currentYear.getClose().doubleValue();

    // Calculate EMAs
    List<TechnicalIndicator<Double>> ema5 =
        technicalAnalysisService.calculateEMA(symbol, yearlyData, config.getEma5Period());
    List<TechnicalIndicator<Double>> ema20 =
        technicalAnalysisService.calculateEMA(symbol, yearlyData, config.getEma20Period());

    if (ema5 == null || ema5.size() < 2 || ema20 == null || ema20.size() < 1) {
      log.debug("Insufficient EMA data for {}", symbol);
      return YearlyTrendResult.insufficientData();
    }

    double currentEma5 = ema5.get(0).getValue();
    double previousEma5 = ema5.get(1).getValue();
    double currentEma20 = ema20.get(0).getValue();

    // Calculate EMA 5 slope
    double emaSlope = calculateEmaSlope(currentEma5, previousEma5);

    // Evaluate each yearly condition independently so filters can be toggled
    boolean closeAboveEma5 = currentClose > currentEma5;
    boolean ema5AboveEma20 = currentEma5 > currentEma20;
    boolean emaSlopePositive = emaSlope > config.getYearlyEmaSlopeThreshold();

    boolean isBullish =
        passes(config.isYearlyRequireCloseAboveEma5(), closeAboveEma5)
            && passes(config.isYearlyRequireEma5AboveEma20(), ema5AboveEma20)
            && passes(config.isYearlyRequirePositiveSlope(), emaSlopePositive);

    return YearlyTrendResult.builder()
        .symbol(symbol)
        .signalDate(signalDate)
        .year(currentYear.getDate().getYear())
        .close(currentClose)
        .currentEma5(currentEma5)
        .currentEma20(currentEma20)
        .emaSlope(emaSlope)
        .closeAboveEma5(closeAboveEma5)
        .ema5AboveEma20(ema5AboveEma20)
        .emaSlopePositive(emaSlopePositive)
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
