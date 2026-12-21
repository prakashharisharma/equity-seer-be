package com.equityseer.service.trading;

import com.equityseer.config.MultiTimeframeStrategyConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.entity.trading.MonthlyExitResult;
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
public class MonthlyExitAnalyzer {

  private final StockOHLCVService stockOHLCVService;
  private final TechnicalAnalysisService technicalAnalysisService;

  /**
   * Analyze monthly exit signals for a given date.
   *
   * @param symbol Stock symbol
   * @param signalDate The monthly signal date
   * @param entryPrice Entry price of the position
   * @param entryDate Entry date of the position
   * @param highestCloseSinceEntry Highest close since entry (for trailing stop)
   * @param config Strategy configuration
   * @return MonthlyExitResult with analysis data
   */
  public MonthlyExitResult analyzeMonthlyExit(
      String symbol,
      LocalDate signalDate,
      Double entryPrice,
      LocalDate entryDate,
      Double highestCloseSinceEntry,
      MultiTimeframeStrategyConfig config) {

    // Get completed monthly data up to the signal date
    // Need at least 2 candles for comparison
    List<StockOHLCV> monthlyData =
        stockOHLCVService.get(symbol, TimeFrame.MONTHLY, 100, signalDate);

    if (monthlyData == null || monthlyData.size() < 2) {
      log.debug(
          "Insufficient monthly data for {}: {}",
          symbol,
          monthlyData != null ? monthlyData.size() : 0);
      return MonthlyExitResult.insufficientData();
    }

    // Index 0 is the latest completed monthly candle
    StockOHLCV currentMonth = monthlyData.get(0);
    StockOHLCV previousMonth = monthlyData.get(1);

    double curClose = currentMonth.getClose().doubleValue();
    double prevClose = previousMonth.getClose().doubleValue();

    // Calculate EMAs
    List<TechnicalIndicator<Double>> ema5 =
        technicalAnalysisService.calculateEMA(symbol, monthlyData, config.getEma5Period());
    List<TechnicalIndicator<Double>> ema20 =
        technicalAnalysisService.calculateEMA(symbol, monthlyData, config.getEma20Period());

    // Calculate ATR
    List<TechnicalIndicator<Double>> atr =
        technicalAnalysisService.calculateATR(symbol, monthlyData, config.getAtrPeriod());

    if (ema5 == null
        || ema5.size() < 2
        || ema20 == null
        || ema20.size() < 2
        || atr == null
        || atr.isEmpty()) {
      log.debug("Insufficient indicator data for {}", symbol);
      return MonthlyExitResult.insufficientData();
    }

    double curEma5 = ema5.get(0).getValue();
    double curEma20 = ema20.get(0).getValue();
    double prevEma5 = ema5.get(1).getValue();
    double prevEma20 = ema20.get(1).getValue();
    double currentAtr = atr.get(0).getValue();

    // Evaluate exit strategies
    boolean exitA = evaluateExitA(curClose, curEma20, config);
    boolean exitB = evaluateExitB(prevEma5, prevEma20, curEma5, curEma20, config);
    boolean exitC = evaluateExitC(highestCloseSinceEntry, currentAtr, curClose, config);

    // Calculate stop loss and trailing stop
    double stopLoss = calculateStopLoss(entryPrice, currentAtr, config);
    double trailingStop = calculateTrailingStop(highestCloseSinceEntry, currentAtr, config);

    return MonthlyExitResult.builder()
        .symbol(symbol)
        .signalDate(signalDate)
        .month(currentMonth.getDate())
        .curClose(curClose)
        .curEma5(curEma5)
        .curEma20(curEma20)
        .prevEma5(prevEma5)
        .prevEma20(prevEma20)
        .currentAtr(currentAtr)
        .stopLoss(stopLoss)
        .trailingStop(trailingStop)
        .exitA(exitA)
        .exitB(exitB)
        .exitC(exitC)
        .shouldExit(exitA || exitB || exitC)
        .build();
  }

  /**
   * Exit A: Monthly close < EMA 20.
   *
   * @param curClose Current monthly close
   * @param curEma20 Current monthly EMA 20
   * @param config Strategy configuration
   * @return true if exit condition is met
   */
  private boolean evaluateExitA(
      double curClose, double curEma20, MultiTimeframeStrategyConfig config) {
    if (!config.isUseExitA()) {
      return false;
    }
    return curClose < curEma20;
  }

  /**
   * Exit B: Monthly EMA 5 crosses below EMA 20.
   *
   * @param prevEma5 Previous monthly EMA 5
   * @param prevEma20 Previous monthly EMA 20
   * @param curEma5 Current monthly EMA 5
   * @param curEma20 Current monthly EMA 20
   * @param config Strategy configuration
   * @return true if exit condition is met
   */
  private boolean evaluateExitB(
      double prevEma5,
      double prevEma20,
      double curEma5,
      double curEma20,
      MultiTimeframeStrategyConfig config) {
    if (!config.isUseExitB()) {
      return false;
    }
    return prevEma5 >= prevEma20 && curEma5 < curEma20;
  }

  /**
   * Exit C: ATR trailing stop is triggered.
   *
   * @param highestCloseSinceEntry Highest close since entry
   * @param currentAtr Current ATR value
   * @param curClose Current close
   * @param config Strategy configuration
   * @return true if exit condition is met
   */
  private boolean evaluateExitC(
      double highestCloseSinceEntry,
      double currentAtr,
      double curClose,
      MultiTimeframeStrategyConfig config) {
    if (!config.isUseExitC()) {
      return false;
    }

    double trailingStop = calculateTrailingStop(highestCloseSinceEntry, currentAtr, config);
    return curClose < trailingStop;
  }

  /**
   * Calculate initial stop loss.
   *
   * @param entryPrice Entry price
   * @param atr Current ATR value
   * @param config Strategy configuration
   * @return Stop loss price
   */
  private double calculateStopLoss(
      double entryPrice, double atr, MultiTimeframeStrategyConfig config) {
    return entryPrice - (atr * config.getAtrStopLossMultiplier());
  }

  /**
   * Calculate trailing stop.
   *
   * @param highestCloseSinceEntry Highest close since entry
   * @param atr Current ATR value
   * @param config Strategy configuration
   * @return Trailing stop price
   */
  private double calculateTrailingStop(
      double highestCloseSinceEntry, double atr, MultiTimeframeStrategyConfig config) {
    return highestCloseSinceEntry - (atr * config.getAtrTrailingStopMultiplier());
  }
}
