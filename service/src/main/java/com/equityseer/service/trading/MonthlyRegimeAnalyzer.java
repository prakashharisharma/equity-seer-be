package com.equityseer.service.trading;

import com.equityseer.config.MultiTimeframeStrategyConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.entity.trading.MonthlyRegimeResult;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.service.technical.TechnicalAnalysisService;
import com.equityseer.type.MarketRegime;
import com.equityseer.type.TimeFrame;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class MonthlyRegimeAnalyzer {

  private final StockOHLCVService stockOHLCVService;
  private final TechnicalAnalysisService technicalAnalysisService;

  /**
   * Analyze monthly market regime for a given date.
   *
   * @param symbol Stock symbol
   * @param signalDate The monthly signal date
   * @param config Strategy configuration
   * @return MonthlyRegimeResult with analysis data
   */
  public MonthlyRegimeResult analyzeMonthlyRegime(
      String symbol, LocalDate signalDate, MultiTimeframeStrategyConfig config) {

    // Get completed monthly data up to the signal date
    // Need at least breakoutLookback + 1 candles for breakout calculation
    int requiredCandles = config.getBreakoutLookback() + 2;
    List<StockOHLCV> monthlyData =
        stockOHLCVService.get(symbol, TimeFrame.MONTHLY, requiredCandles, signalDate);

    if (monthlyData == null || monthlyData.size() < requiredCandles) {
      log.debug(
          "Insufficient monthly data for {}: {} (required: {})",
          symbol,
          monthlyData != null ? monthlyData.size() : 0,
          requiredCandles);
      return MonthlyRegimeResult.insufficientData();
    }

    // Index 0 is the latest completed monthly candle
    StockOHLCV currentMonth = monthlyData.get(0);
    StockOHLCV previousMonth = monthlyData.get(1);

    double currentClose = currentMonth.getClose().doubleValue();

    // Calculate EMAs
    List<TechnicalIndicator<Double>> ema5 =
        technicalAnalysisService.calculateEMA(symbol, monthlyData, config.getEma5Period());
    List<TechnicalIndicator<Double>> ema20 =
        technicalAnalysisService.calculateEMA(symbol, monthlyData, config.getEma20Period());

    // Calculate ADX
    List<TechnicalIndicator<Double>> adx =
        technicalAnalysisService.calculateADX(symbol, monthlyData, config.getAdxPeriod());

    // Calculate ATR
    List<TechnicalIndicator<Double>> atr =
        technicalAnalysisService.calculateATR(symbol, monthlyData, config.getAtrPeriod());

    if (ema5 == null
        || ema5.size() < 2
        || ema20 == null
        || ema20.size() < 1
        || adx == null
        || adx.isEmpty()
        || atr == null
        || atr.isEmpty()) {
      log.debug("Insufficient indicator data for {}", symbol);
      return MonthlyRegimeResult.insufficientData();
    }

    double currentEma5 = ema5.get(0).getValue();
    double previousEma5 = ema5.get(1).getValue();
    double currentEma20 = ema20.get(0).getValue();
    double currentAdx = adx.get(0).getValue();
    double currentAtr = atr.get(0).getValue();

    // Calculate EMA separation
    double emaSeparation = calculateEmaSeparation(currentEma5, currentEma20, currentClose);

    // Calculate EMA slope
    double emaSlope = calculateEmaSlope(currentEma5, previousEma5);

    // Calculate breakout
    boolean isBreakout = calculateBreakout(monthlyData, config.getBreakoutLookback());

    // Classify regime
    MarketRegime regime = classifyRegime(emaSeparation, emaSlope, currentAdx, config);

    return MonthlyRegimeResult.builder()
        .symbol(symbol)
        .signalDate(signalDate)
        .month(currentMonth.getDate())
        .close(currentClose)
        .currentEma5(currentEma5)
        .currentEma20(currentEma20)
        .emaSeparation(emaSeparation)
        .emaSlope(emaSlope)
        .currentAdx(currentAdx)
        .currentAtr(currentAtr)
        .isBreakout(isBreakout)
        .regime(regime)
        .hasSufficientData(true)
        .build();
  }

  /**
   * Calculate EMA separation as percentage of close price.
   *
   * @param ema5 Current EMA 5 value
   * @param ema20 Current EMA 20 value
   * @param close Current close price
   * @return EMA separation percentage
   */
  private double calculateEmaSeparation(double ema5, double ema20, double close) {
    if (close == 0) {
      return 0.0;
    }
    return (Math.abs(ema5 - ema20) / close) * 100.0;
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

  /**
   * Calculate if current close is a breakout above previous N-month high.
   *
   * @param monthlyData Monthly OHLCV data (newest first)
   * @param lookback Number of previous months to consider
   * @return true if breakout, false otherwise
   */
  private boolean calculateBreakout(List<StockOHLCV> monthlyData, int lookback) {
    if (monthlyData.size() < lookback + 1) {
      return false;
    }

    double currentClose = monthlyData.get(0).getClose().doubleValue();

    // Find highest high in previous lookback candles (excluding current)
    double highestHigh = Double.MIN_VALUE;
    for (int i = 1; i <= lookback && i < monthlyData.size(); i++) {
      double high = monthlyData.get(i).getHigh().doubleValue();
      if (high > highestHigh) {
        highestHigh = high;
      }
    }

    return currentClose > highestHigh;
  }

  /**
   * Classify market regime based on EMA separation, slope and ADX.
   *
   * @param emaSeparation EMA separation percentage
   * @param emaSlope EMA slope percentage
   * @param adx ADX value
   * @param config Strategy configuration
   * @return MarketRegime classification
   */
  private MarketRegime classifyRegime(
      double emaSeparation, double emaSlope, double adx, MultiTimeframeStrategyConfig config) {

    boolean emaSlopePositive = emaSlope > 0;
    boolean strongTrend = emaSeparation > config.getEmaSeparationWeakTrendThreshold();
    boolean weakTrend =
        emaSeparation > config.getEmaSeparationSidewaysThreshold()
            && emaSeparation <= config.getEmaSeparationWeakTrendThreshold();
    boolean sideways = emaSeparation <= config.getEmaSeparationSidewaysThreshold();

    boolean strongAdx = adx > config.getMonthlyAdxDevelopingThreshold();
    boolean developingAdx =
        adx > config.getMonthlyAdxWeakThreshold()
            && adx <= config.getMonthlyAdxDevelopingThreshold();
    boolean weakAdx = adx <= config.getMonthlyAdxWeakThreshold();

    if (strongTrend && emaSlopePositive && strongAdx) {
      return MarketRegime.BULLISH_TREND;
    } else if (strongTrend && !emaSlopePositive) {
      return MarketRegime.BEARISH_TREND;
    } else if (sideways && weakAdx) {
      return MarketRegime.SIDEWAYS;
    } else if ((weakTrend || developingAdx) && emaSlopePositive) {
      return MarketRegime.DEVELOPING_TREND;
    } else if ((weakTrend || developingAdx) && !emaSlopePositive) {
      return MarketRegime.BEARISH_TREND;
    } else {
      return MarketRegime.SIDEWAYS;
    }
  }
}
