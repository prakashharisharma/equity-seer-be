package com.equityseer.service.trading;

import com.equityseer.config.MultiTimeframeStrategyConfig;
import com.equityseer.entity.trading.BacktestExperiment;
import com.equityseer.entity.trading.BacktestResult;
import com.equityseer.entity.trading.ComparisonReport;
import com.equityseer.entity.trading.MonthlyEntryResult;
import com.equityseer.entity.trading.MonthlyRegimeResult;
import com.equityseer.entity.trading.PerformanceMetrics;
import com.equityseer.entity.trading.QuarterlyTrendResult;
import com.equityseer.entity.trading.TradeSignal;
import com.equityseer.entity.trading.YearlyTrendResult;
import com.equityseer.type.MonthlyEntryStrategy;
import com.equityseer.util.CompletedCandleSelector;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class MultiTimeframeTradingStrategy {

  private final YearlyTrendAnalyzer yearlyTrendAnalyzer;
  private final QuarterlyTrendAnalyzer quarterlyTrendAnalyzer;
  private final MonthlyRegimeAnalyzer monthlyRegimeAnalyzer;
  private final MonthlyEntryAnalyzer monthlyEntryAnalyzer;
  private final MonthlyExitAnalyzer monthlyExitAnalyzer;
  private final BacktestEngine backtestEngine;
  private final BacktestPerformanceAnalyzer performanceAnalyzer;

  /**
   * Generate a trading signal for a stock at a given date.
   *
   * @param symbol Stock symbol
   * @param signalDate Signal date
   * @param config Strategy configuration
   * @return TradeSignal or null if no signal
   */
  public TradeSignal generateSignal(
      String symbol, LocalDate signalDate, MultiTimeframeStrategyConfig config) {

    log.info("Generating signal for {} on {}", symbol, signalDate);

    // 1. Macro Analysis (Yearly)
    YearlyTrendResult yearly = evaluateYearly(symbol, signalDate, config);
    if (config.isUseYearlyTrendFilter() && !isYearlyEligible(yearly)) {
      return null;
    }

    // 2. Intermediate Analysis (Quarterly)
    QuarterlyTrendResult quarterly = evaluateQuarterly(symbol, signalDate, config);
    if (config.isUseQuarterlyTrendFilter() && !isQuarterlyEligible(quarterly)) {
      return null;
    }

    // 3. Execution Analysis (Monthly)
    MonthlyRegimeResult regime =
        monthlyRegimeAnalyzer.analyzeMonthlyRegime(symbol, signalDate, config);
    if (!regime.isHasSufficientData()) {
      return null;
    }

    MonthlyEntryResult entry = monthlyEntryAnalyzer.analyzeMonthlyEntry(symbol, signalDate, config);
    if (!entry.isHasSufficientData() || !entry.isHasEntrySignal()) {
      return null;
    }

    return buildSignal(symbol, signalDate, yearly, quarterly, regime, entry);
  }

  /**
   * Evaluate the yearly trend filter independently.
   *
   * @param symbol Stock symbol
   * @param signalDate Monthly signal date
   * @param config Strategy configuration
   * @return YearlyTrendResult including insufficient-data cases
   */
  public YearlyTrendResult evaluateYearly(
      String symbol, LocalDate signalDate, MultiTimeframeStrategyConfig config) {
    LocalDate yearlyAsOf =
        CompletedCandleSelector.completedYearlyEnd(
            signalDate, config.isUseRunningHigherTimeframes());
    return yearlyTrendAnalyzer.analyzeYearlyTrend(symbol, yearlyAsOf, config);
  }

  /**
   * Evaluate the quarterly trend filter independently.
   *
   * @param symbol Stock symbol
   * @param signalDate Monthly signal date
   * @param config Strategy configuration
   * @return QuarterlyTrendResult including insufficient-data cases
   */
  public QuarterlyTrendResult evaluateQuarterly(
      String symbol, LocalDate signalDate, MultiTimeframeStrategyConfig config) {
    LocalDate quarterlyAsOf =
        CompletedCandleSelector.completedQuarterlyEnd(
            signalDate, config.isUseRunningHigherTimeframes());
    return quarterlyTrendAnalyzer.analyzeQuarterlyTrend(symbol, quarterlyAsOf, config);
  }

  /**
   * Evaluate monthly entry strategies independently.
   *
   * @param symbol Stock symbol
   * @param signalDate Monthly signal date
   * @param config Strategy configuration
   * @return MonthlyEntryResult including insufficient-data cases
   */
  public MonthlyEntryResult evaluateMonthly(
      String symbol, LocalDate signalDate, MultiTimeframeStrategyConfig config) {
    LocalDate monthlyAsOf = CompletedCandleSelector.completedMonthlyEnd(signalDate);
    return monthlyEntryAnalyzer.analyzeMonthlyEntry(symbol, monthlyAsOf, config);
  }

  public boolean isYearlyEligible(YearlyTrendResult yearly) {
    return yearly != null && yearly.isHasSufficientData() && yearly.isBullish();
  }

  public boolean isQuarterlyEligible(QuarterlyTrendResult quarterly) {
    return quarterly != null && quarterly.isHasSufficientData() && quarterly.isBullish();
  }

  public boolean hasMonthlyEntrySignal(MonthlyEntryResult entry) {
    return entry != null && entry.isHasSufficientData() && entry.isHasEntrySignal();
  }

  private TradeSignal buildSignal(
      String symbol,
      LocalDate date,
      YearlyTrendResult yearly,
      QuarterlyTrendResult quarterly,
      MonthlyRegimeResult regime,
      MonthlyEntryResult entry) {
    return TradeSignal.builder()
        .symbol(symbol)
        .signalDate(date)
        .signalType(com.equityseer.type.TradingSignal.BUY)
        .triggeredStrategies(entry.getTriggeredStrategies())
        .yearlyEma5(yearly.getCurrentEma5())
        .yearlyEma20(yearly.getCurrentEma20())
        .yearlyEmaSlope(yearly.getEmaSlope())
        .quarterlyEma5(quarterly.getCurrentEma5())
        .quarterlyEma20(quarterly.getCurrentEma20())
        .quarterlyEmaSlope(quarterly.getEmaSlope())
        .quarterlyAdx(quarterly.getCurrentAdx())
        .monthlyEma5(regime.getCurrentEma5())
        .monthlyEma20(regime.getCurrentEma20())
        .monthlyEmaSlope(regime.getEmaSlope())
        .monthlyAdx(regime.getCurrentAdx())
        .monthlyAtr(regime.getCurrentAtr())
        .marketRegime(regime.getRegime())
        .emaSeparation(regime.getEmaSeparation())
        .build();
  }

  /**
   * Run a single backtest experiment.
   *
   * @param experiment Backtest experiment configuration
   * @param config Strategy configuration
   * @return BacktestResult
   */
  public BacktestResult runBacktest(
      BacktestExperiment experiment, MultiTimeframeStrategyConfig config) {

    log.info("Running backtest experiment: {}", experiment.getName());

    BacktestResult result = backtestEngine.runBacktest(experiment, config);

    log.info(
        "Backtest completed: {} trades, {}% return",
        result.getTotalTrades(), result.getTotalReturn());

    return result;
  }

  /**
   * Run multiple backtest experiments and compare results.
   *
   * @param experiments List of backtest experiments
   * @param config Strategy configuration
   * @return ComparisonReport
   */
  public ComparisonReport runComparativeBacktests(
      List<BacktestExperiment> experiments, MultiTimeframeStrategyConfig config) {

    log.info("Running {} comparative backtest experiments", experiments.size());

    List<BacktestResult> results = new java.util.ArrayList<>();

    for (BacktestExperiment experiment : experiments) {
      BacktestResult result = backtestEngine.runBacktest(experiment, config);
      results.add(result);
    }

    // Get date range from first experiment
    LocalDate startDate = experiments.get(0).getStartDate();
    LocalDate endDate = experiments.get(0).getEndDate();

    ComparisonReport report = performanceAnalyzer.compareResults(results, startDate, endDate);

    log.info("Comparative backtests completed");

    return report;
  }

  /**
   * Create default backtest experiments as specified in requirements.
   *
   * @param startDate Start date
   * @param endDate End date
   * @param initialCapital Initial capital
   * @return List of default experiments
   */
  public List<BacktestExperiment> createDefaultExperiments(
      LocalDate startDate, LocalDate endDate, double initialCapital) {

    Set<MonthlyEntryStrategy> allStrategies =
        Set.of(
            MonthlyEntryStrategy.EMA_BULLISH_CROSSOVER,
            MonthlyEntryStrategy.BULLISH_REVERSAL,
            MonthlyEntryStrategy.BULLISH_CONTINUATION);

    List<BacktestExperiment> experiments = new java.util.ArrayList<>();

    // Individual Strategy Experiments
    addIndividualExperiments(experiments, startDate, endDate, initialCapital);

    // Combined Strategy Experiments
    addCombinedExperiments(experiments, allStrategies, startDate, endDate, initialCapital);

    return experiments;
  }

  private void addIndividualExperiments(
      List<BacktestExperiment> experiments, LocalDate start, LocalDate end, double capital) {
    experiments.add(
        buildExperiment(
            "E1 - Strategy A",
            Set.of(MonthlyEntryStrategy.EMA_BULLISH_CROSSOVER),
            false,
            false,
            start,
            end,
            capital));
    experiments.add(
        buildExperiment(
            "E2 - Strategy B",
            Set.of(MonthlyEntryStrategy.BULLISH_REVERSAL),
            false,
            false,
            start,
            end,
            capital));
    experiments.add(
        buildExperiment(
            "E3 - Strategy C",
            Set.of(MonthlyEntryStrategy.BULLISH_CONTINUATION),
            false,
            false,
            start,
            end,
            capital));
  }

  private void addCombinedExperiments(
      List<BacktestExperiment> experiments,
      Set<MonthlyEntryStrategy> all,
      LocalDate start,
      LocalDate end,
      double capital) {
    experiments.add(buildExperiment("E4 - All Strategies", all, false, false, start, end, capital));
    experiments.add(
        buildExperiment("E5 - All Strategies + EMA Slope", all, true, false, start, end, capital));
    experiments.add(
        buildExperiment("E6 - All Strategies + ADX", all, false, true, start, end, capital));
    experiments.add(
        buildExperiment(
            "E7 - All Strategies + EMA Slope + ADX", all, true, true, start, end, capital));
  }

  private BacktestExperiment buildExperiment(
      String name,
      Set<MonthlyEntryStrategy> strategies,
      boolean emaFilter,
      boolean adxFilter,
      LocalDate start,
      LocalDate end,
      double capital) {
    return BacktestExperiment.builder()
        .id(UUID.randomUUID().toString())
        .name(name)
        .description(name + " with configured filters")
        .enabledStrategies(strategies)
        .useMonthlyEmaSlopeFilter(emaFilter)
        .useMonthlyAdxFilter(adxFilter)
        .startDate(start)
        .endDate(end)
        .initialCapital(capital)
        .maxSimultaneousHoldings(10)
        .exitStrategy("A")
        .build();
  }

  /**
   * Analyze performance of a backtest result.
   *
   * @param result Backtest result
   * @param startDate Start date
   * @param endDate End date
   * @return PerformanceMetrics
   */
  public PerformanceMetrics analyzePerformance(
      BacktestResult result, LocalDate startDate, LocalDate endDate) {

    return performanceAnalyzer.analyzePerformance(result, startDate, endDate);
  }
}
