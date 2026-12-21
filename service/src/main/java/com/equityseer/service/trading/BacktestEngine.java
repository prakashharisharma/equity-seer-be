package com.equityseer.service.trading;

import com.equityseer.config.MultiTimeframeStrategyConfig;
import com.equityseer.entity.stock.Stock;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.entity.trading.BacktestExperiment;
import com.equityseer.entity.trading.BacktestResult;
import com.equityseer.entity.trading.MonthlyEntryResult;
import com.equityseer.entity.trading.MonthlyExitResult;
import com.equityseer.entity.trading.MonthlyRegimeResult;
import com.equityseer.entity.trading.PortfolioPosition;
import com.equityseer.entity.trading.QuarterlyTrendResult;
import com.equityseer.entity.trading.TradeSignal;
import com.equityseer.entity.trading.YearlyTrendResult;
import com.equityseer.service.StockService;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.type.MonthlyEntryStrategy;
import com.equityseer.type.TimeFrame;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class BacktestEngine {

  private final StockService stockService;
  private final StockOHLCVService stockOHLCVService;
  private final YearlyTrendAnalyzer yearlyTrendAnalyzer;
  private final QuarterlyTrendAnalyzer quarterlyTrendAnalyzer;
  private final MonthlyRegimeAnalyzer monthlyRegimeAnalyzer;
  private final MonthlyEntryAnalyzer monthlyEntryAnalyzer;
  private final MonthlyExitAnalyzer monthlyExitAnalyzer;
  private final RiskManagementService riskManagementService;
  private final PortfolioPositionManager portfolioPositionManager;

  /**
   * Run a backtest experiment.
   *
   * @param experiment Backtest experiment configuration
   * @param config Strategy configuration
   * @return BacktestResult with performance data
   */
  public BacktestResult runBacktest(
      BacktestExperiment experiment, MultiTimeframeStrategyConfig config) {

    log.info("Starting backtest: {}", experiment.getName());

    // Initialize portfolio
    portfolioPositionManager.clearAllPositions();
    double portfolioEquity = experiment.getInitialCapital();

    // Get list of stocks to backtest
    List<Stock> stocks = stockService.list();
    log.info("Backtesting {} stocks", stocks.size());

    // Iterate through monthly periods
    LocalDate currentDate = experiment.getStartDate();
    while (!currentDate.isAfter(experiment.getEndDate())) {

      // Get end of month for this period
      LocalDate monthEnd = YearMonth.from(currentDate).atEndOfMonth();

      log.debug("Processing month: {}", monthEnd);

      // Update existing positions
      portfolioPositionManager.updateAllPositions(monthEnd, config);

      // Check for exits on existing positions
      checkExits(monthEnd, config);

      // Check for new entries
      checkEntries(stocks, monthEnd, experiment, config, portfolioEquity);

      // Update portfolio equity based on unrealized PnL
      portfolioEquity += portfolioPositionManager.getTotalUnrealizedPnL();

      // Move to next month
      currentDate = monthEnd.plusDays(1);
    }

    // Close all remaining positions at end date
    closeAllPositions(experiment.getEndDate(), config);

    // Calculate final performance
    double finalEquity =
        experiment.getInitialCapital() + portfolioPositionManager.getTotalRealizedPnL();

    BacktestResult result =
        BacktestResult.builder()
            .experimentId(experiment.getId())
            .experimentName(experiment.getName())
            .initialCapital(experiment.getInitialCapital())
            .finalEquity(finalEquity)
            .totalReturn(
                ((finalEquity - experiment.getInitialCapital()) / experiment.getInitialCapital())
                    * 100.0)
            .totalTrades(portfolioPositionManager.getAllClosedPositions().size())
            .closedPositions(new ArrayList<>(portfolioPositionManager.getAllClosedPositions()))
            .build();

    log.info(
        "Backtest completed: {} trades, Total Return: {}%",
        result.getTotalTrades(), result.getTotalReturn());

    return result;
  }

  /**
   * Check for exit signals on existing positions.
   *
   * @param currentDate Current date
   * @param config Strategy configuration
   */
  private void checkExits(LocalDate currentDate, MultiTimeframeStrategyConfig config) {

    List<PortfolioPosition> openPositions = portfolioPositionManager.getAllOpenPositions();

    for (PortfolioPosition position : openPositions) {
      try {
        MonthlyExitResult exitResult =
            monthlyExitAnalyzer.analyzeMonthlyExit(
                position.getSymbol(),
                currentDate,
                position.getEntryPrice(),
                position.getEntryDate(),
                position.getHighestCloseSinceEntry(),
                config);

        if (exitResult.isShouldExit()) {
          // Determine exit reason
          String exitReason = determineExitReason(exitResult);

          // Get exit price (current close)
          List<StockOHLCV> data =
              stockOHLCVService.get(position.getSymbol(), TimeFrame.MONTHLY, 1, currentDate);
          double exitPrice =
              data != null && !data.isEmpty()
                  ? data.get(0).getClose().doubleValue()
                  : position.getCurrentPrice();

          portfolioPositionManager.closePosition(
              position.getSymbol(), currentDate, exitPrice, exitReason);
        }

        // Update trailing stop if needed
        if (exitResult.getTrailingStop() > position.getTrailingStop()) {
          position.setTrailingStop(exitResult.getTrailingStop());
        }

      } catch (Exception e) {
        log.error("Error checking exit for {}", position.getSymbol(), e);
      }
    }
  }

  /**
   * Determine exit reason based on exit signals.
   *
   * @param exitResult Exit analysis result
   * @return Exit reason string
   */
  private String determineExitReason(MonthlyExitResult exitResult) {
    if (exitResult.isExitA()) {
      return "Exit A: Monthly close < EMA 20";
    } else if (exitResult.isExitB()) {
      return "Exit B: EMA 5 crossed below EMA 20";
    } else if (exitResult.isExitC()) {
      return "Exit C: ATR trailing stop triggered";
    }
    return "Unknown";
  }

  /**
   * Check for entry signals on all stocks.
   *
   * @param stocks List of stocks to check
   * @param currentDate Current date
   * @param experiment Backtest experiment configuration
   * @param config Strategy configuration
   * @param portfolioEquity Current portfolio equity
   */
  private void checkEntries(
      List<Stock> stocks,
      LocalDate currentDate,
      BacktestExperiment experiment,
      MultiTimeframeStrategyConfig config,
      double portfolioEquity) {

    // Check if we can open new positions
    if (portfolioPositionManager.getOpenPositionCount()
        >= experiment.getMaxSimultaneousHoldings()) {
      return;
    }

    for (Stock stock : stocks) {
      // Skip if already have position
      if (portfolioPositionManager.hasOpenPosition(stock.getSymbol())) {
        continue;
      }

      try {
        // Analyze multi-timeframe conditions
        TradeSignal signal = analyzeSignal(stock.getSymbol(), currentDate, experiment, config);

        if (signal != null && signal.getSignalType() == com.equityseer.type.TradingSignal.BUY) {
          // Calculate position size
          double stopLoss = signal.getStopLoss();
          int quantity =
              riskManagementService.calculatePositionSize(
                  portfolioEquity, signal.getEntryPrice(), stopLoss, config);

          if (quantity > 0) {
            // Open position
            PortfolioPosition position =
                portfolioPositionManager.openPosition(
                    stock.getSymbol(),
                    currentDate,
                    signal.getEntryPrice(),
                    quantity,
                    stopLoss,
                    signal.getTarget(),
                    signal.getTriggeredStrategies().toArray(new MonthlyEntryStrategy[0]));

            if (position != null) {
              // Check if we've reached max positions
              if (portfolioPositionManager.getOpenPositionCount()
                  >= experiment.getMaxSimultaneousHoldings()) {
                break;
              }
            }
          }
        }

      } catch (Exception e) {
        log.error("Error checking entry for {}", stock.getSymbol(), e);
      }
    }
  }

  /**
   * Analyze trading signal for a stock.
   *
   * @param symbol Stock symbol
   * @param currentDate Current date
   * @param experiment Backtest experiment configuration
   * @param config Strategy configuration
   * @return TradeSignal or null if no signal
   */
  private TradeSignal analyzeSignal(
      String symbol,
      LocalDate currentDate,
      BacktestExperiment experiment,
      MultiTimeframeStrategyConfig config) {

    // Analyze yearly trend
    YearlyTrendResult yearlyResult =
        yearlyTrendAnalyzer.analyzeYearlyTrend(symbol, currentDate, config);
    if (!yearlyResult.isHasSufficientData() || !yearlyResult.isBullish()) {
      return null;
    }

    // Analyze quarterly trend
    QuarterlyTrendResult quarterlyResult =
        quarterlyTrendAnalyzer.analyzeQuarterlyTrend(symbol, currentDate, config);
    if (!quarterlyResult.isHasSufficientData() || !quarterlyResult.isBullish()) {
      return null;
    }

    // Analyze monthly regime
    MonthlyRegimeResult regimeResult =
        monthlyRegimeAnalyzer.analyzeMonthlyRegime(symbol, currentDate, config);
    if (!regimeResult.isHasSufficientData()) {
      return null;
    }

    // Apply filters
    if (shouldSkipFilters(experiment, regimeResult, config)) {
      return null;
    }

    // Analyze monthly entry
    MonthlyEntryResult entryResult =
        monthlyEntryAnalyzer.analyzeMonthlyEntry(symbol, currentDate, config);
    if (!entryResult.isHasSufficientData() || !entryResult.isHasEntrySignal()) {
      return null;
    }

    // Check if any of the enabled strategies triggered
    Set<MonthlyEntryStrategy> triggeredStrategies = entryResult.getTriggeredStrategies();
    Set<MonthlyEntryStrategy> enabledStrategies = experiment.getEnabledStrategies();

    if (triggeredStrategies.stream().noneMatch(enabledStrategies::contains)) {
      return null;
    }

    // Calculate entry price (next month's open)
    double entryPrice = calculateEntryPrice(symbol, currentDate, regimeResult.getClose());

    // Calculate stop loss
    double stopLoss =
        riskManagementService.calculateStopLoss(entryPrice, regimeResult.getCurrentAtr(), config);

    // Build signal
    return buildTradeSignal(
        symbol,
        currentDate,
        triggeredStrategies,
        entryPrice,
        stopLoss,
        yearlyResult,
        quarterlyResult,
        regimeResult);
  }

  private boolean shouldSkipFilters(
      BacktestExperiment experiment,
      MonthlyRegimeResult regimeResult,
      MultiTimeframeStrategyConfig config) {
    if (experiment.isUseMonthlyEmaSlopeFilter()
        && regimeResult.getEmaSlope() <= config.getMonthlyEmaSlopeFilterThreshold()) {
      return true;
    }
    return experiment.isUseMonthlyAdxFilter()
        && regimeResult.getCurrentAdx() <= config.getMonthlyAdxFilterThreshold();
  }

  private double calculateEntryPrice(String symbol, LocalDate currentDate, double defaultPrice) {
    LocalDate nextMonth = currentDate.plusMonths(1);
    List<StockOHLCV> nextMonthData = stockOHLCVService.get(symbol, TimeFrame.MONTHLY, 1, nextMonth);
    return nextMonthData != null && !nextMonthData.isEmpty()
        ? nextMonthData.get(0).getOpen().doubleValue()
        : defaultPrice;
  }

  private TradeSignal buildTradeSignal(
      String symbol,
      LocalDate currentDate,
      Set<MonthlyEntryStrategy> triggeredStrategies,
      double entryPrice,
      double stopLoss,
      YearlyTrendResult yearlyResult,
      QuarterlyTrendResult quarterlyResult,
      MonthlyRegimeResult regimeResult) {
    return TradeSignal.builder()
        .symbol(symbol)
        .signalDate(currentDate)
        .signalType(com.equityseer.type.TradingSignal.BUY)
        .triggeredStrategies(triggeredStrategies)
        .entryPrice(entryPrice)
        .stopLoss(stopLoss)
        .yearlyEma5(yearlyResult.getCurrentEma5())
        .yearlyEma20(yearlyResult.getCurrentEma20())
        .yearlyEmaSlope(yearlyResult.getEmaSlope())
        .quarterlyEma5(quarterlyResult.getCurrentEma5())
        .quarterlyEma20(quarterlyResult.getCurrentEma20())
        .quarterlyEmaSlope(quarterlyResult.getEmaSlope())
        .quarterlyAdx(quarterlyResult.getCurrentAdx())
        .monthlyEma5(regimeResult.getCurrentEma5())
        .monthlyEma20(regimeResult.getCurrentEma20())
        .monthlyEmaSlope(regimeResult.getEmaSlope())
        .monthlyAdx(regimeResult.getCurrentAdx())
        .monthlyAtr(regimeResult.getCurrentAtr())
        .marketRegime(regimeResult.getRegime())
        .emaSeparation(regimeResult.getEmaSeparation())
        .build();
  }

  /**
   * Close all remaining positions at end of backtest.
   *
   * @param endDate End date
   * @param config Strategy configuration
   */
  private void closeAllPositions(LocalDate endDate, MultiTimeframeStrategyConfig config) {

    List<PortfolioPosition> openPositions = portfolioPositionManager.getAllOpenPositions();

    for (PortfolioPosition position : openPositions) {
      try {
        List<StockOHLCV> data =
            stockOHLCVService.get(position.getSymbol(), TimeFrame.MONTHLY, 1, endDate);
        double exitPrice =
            data != null && !data.isEmpty()
                ? data.get(0).getClose().doubleValue()
                : position.getCurrentPrice();

        portfolioPositionManager.closePosition(
            position.getSymbol(), endDate, exitPrice, "Backtest end");
      } catch (Exception e) {
        log.error("Error closing position for {}", position.getSymbol(), e);
      }
    }
  }
}
