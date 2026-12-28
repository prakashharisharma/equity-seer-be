package com.equityseer.service.engine.backtest;

import com.equityseer.config.engine.BacktestConfig;
import com.equityseer.config.engine.EngineConfig;
import com.equityseer.modal.engine.BacktestReport;
import com.equityseer.modal.engine.BacktestRun;
import com.equityseer.modal.engine.ClosedTrade;
import com.equityseer.modal.engine.EquityPoint;
import com.equityseer.modal.engine.PerformanceMetrics;
import com.equityseer.modal.engine.SimulationResult;
import com.equityseer.modal.engine.SkippedSignal;
import com.equityseer.modal.engine.WalkForwardFold;
import com.equityseer.service.engine.MultiTimeframeAnalysisService;
import com.equityseer.service.engine.filter.MarketRegimeService;
import com.equityseer.service.engine.indicator.IndicatorSnapshotService;
import com.equityseer.service.engine.portfolio.PortfolioSimulator;
import com.equityseer.service.engine.signal.SignalService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Runs the parameter grid on the training split only, carries the selected set to validation and
 * test, adds the default parameters on every split for reference, and walks forward with
 * re-selection on each training window.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BacktestService {

  private static final double MIN_SELECTION_PROFIT_FACTOR = 1.0;

  private final BacktestDataService backtestDataService;
  private final MultiTimeframeAnalysisService analysisService;
  private final MarketRegimeService marketRegimeService;
  private final SignalService signalService;
  private final IndicatorSnapshotService indicatorSnapshotService;
  private final PortfolioSimulator portfolioSimulator;
  private final PerformanceAnalyzer performanceAnalyzer;

  public BacktestDataSet load(EngineConfig base, BacktestConfig backtest) {
    return backtestDataService.load(base, backtest);
  }

  public BacktestRun run(
      String label,
      ParameterSet parameters,
      BacktestDataSet data,
      LocalDate from,
      LocalDate to,
      EngineConfig base,
      BacktestConfig backtest) {
    long started = System.currentTimeMillis();
    EngineConfig config = parameters.apply(base);
    HistoricalMarket market = market(data, config);
    SimulationResult result =
        portfolioSimulator.run(market, from, to, backtest.getInitialCapital(), config);
    PerformanceMetrics metrics = performanceAnalyzer.analyze(result, data.benchmark(), backtest);
    log.info(
        "{} {} {}..{}: CAGR {} DD {} PF {} trades {} ({} ms)",
        label,
        parameters.name(),
        from,
        to,
        String.format("%.2f", metrics.cagrPct()),
        String.format("%.2f", metrics.maxDrawdownPct()),
        String.format("%.2f", metrics.profitFactor()),
        metrics.trades(),
        System.currentTimeMillis() - started);
    return new BacktestRun(label, parameters.name(), from, to, result, metrics);
  }

  public HistoricalMarket market(BacktestDataSet data, EngineConfig config) {
    return new HistoricalMarket(
        data,
        config,
        analysisService,
        marketRegimeService,
        signalService,
        indicatorSnapshotService);
  }

  /** Signal funnel of a run's parameters over its window. */
  public SignalFunnel funnel(
      BacktestDataSet data, EngineConfig base, ParameterSet parameters, BacktestRun run) {
    return SignalFunnel.of(
        market(data, parameters.apply(base)), data, run.from(), run.to(), run.result());
  }

  public BacktestReport fullReport(
      BacktestDataSet data, EngineConfig base, BacktestConfig backtest, List<ParameterSet> grid) {
    LocalDate trainEnd = backtest.getValidationStart().minusDays(1);
    LocalDate validationEnd = backtest.getTestStart().minusDays(1);
    List<BacktestRun> training =
        grid.stream()
            .map(set -> run("train", set, data, backtest.getStart(), trainEnd, base, backtest))
            .toList();
    BacktestRun selected = selectOrBest(training, backtest);
    ParameterSet chosen = byName(grid, selected.parameterSet());
    BacktestRun validation =
        run(
            "validation",
            chosen,
            data,
            backtest.getValidationStart(),
            validationEnd,
            base,
            backtest);
    BacktestRun test =
        run("test", chosen, data, backtest.getTestStart(), backtest.getEnd(), base, backtest);
    List<BacktestRun> defaults = defaultRuns(data, base, backtest, trainEnd, validationEnd);
    List<WalkForwardFold> folds = walkForward(data, base, backtest, grid);
    SimulationResult stitched = stitchOutOfSample(folds, backtest.getInitialCapital());
    PerformanceMetrics outOfSample =
        performanceAnalyzer.analyze(stitched, data.benchmark(), backtest);
    return new BacktestReport(
        training,
        selected,
        validation,
        test,
        defaults,
        folds,
        outOfSample,
        notes(select(training, backtest).isPresent(), backtest));
  }

  private List<BacktestRun> defaultRuns(
      BacktestDataSet data,
      EngineConfig base,
      BacktestConfig backtest,
      LocalDate trainEnd,
      LocalDate validationEnd) {
    ParameterSet defaults = ParameterSet.defaults();
    return List.of(
        run("default-train", defaults, data, backtest.getStart(), trainEnd, base, backtest),
        run(
            "default-validation",
            defaults,
            data,
            backtest.getValidationStart(),
            validationEnd,
            base,
            backtest),
        run(
            "default-test",
            defaults,
            data,
            backtest.getTestStart(),
            backtest.getEnd(),
            base,
            backtest),
        run(
            "default-full",
            defaults,
            data,
            backtest.getStart(),
            backtest.getEnd(),
            base,
            backtest));
  }

  List<WalkForwardFold> walkForward(
      BacktestDataSet data, EngineConfig base, BacktestConfig backtest, List<ParameterSet> grid) {
    List<WalkForwardFold> folds = new ArrayList<>();
    LocalDate testStart = backtest.getStart().plusMonths(backtest.getWalkForwardTrainMonths());
    while (!testStart.isAfter(backtest.getEnd())) {
      LocalDate trainStart = testStart.minusMonths(backtest.getWalkForwardTrainMonths());
      LocalDate trainEnd = testStart.minusDays(1);
      LocalDate testEnd =
          min(
              testStart.plusMonths(backtest.getWalkForwardTestMonths()).minusDays(1),
              backtest.getEnd());
      int index = folds.size() + 1;
      List<BacktestRun> training =
          grid.stream()
              .map(
                  set ->
                      run("wf" + index + "-train", set, data, trainStart, trainEnd, base, backtest))
              .toList();
      BacktestRun best = selectOrBest(training, backtest);
      BacktestRun test =
          run(
              "wf" + index + "-test",
              byName(grid, best.parameterSet()),
              data,
              testStart,
              testEnd,
              base,
              backtest);
      folds.add(new WalkForwardFold(index, best, test));
      testStart = testStart.plusMonths(backtest.getWalkForwardStepMonths());
    }
    return folds;
  }

  /**
   * Highest Calmar ratio (CAGR / max drawdown) among runs with enough trades and a profit factor of
   * at least 1; empty when no run qualifies. Ties keep grid order.
   */
  static Optional<BacktestRun> select(List<BacktestRun> runs, BacktestConfig backtest) {
    return runs.stream()
        .filter(run -> run.metrics().trades() >= backtest.getMinTradesForSelection())
        .filter(run -> run.metrics().profitFactor() >= MIN_SELECTION_PROFIT_FACTOR)
        .max(Comparator.comparingDouble(BacktestService::selectionScore));
  }

  static BacktestRun selectOrBest(List<BacktestRun> runs, BacktestConfig backtest) {
    return select(runs, backtest)
        .orElseGet(
            () ->
                runs.stream()
                    .max(Comparator.comparingDouble(BacktestService::selectionScore))
                    .orElseThrow());
  }

  static double selectionScore(BacktestRun run) {
    PerformanceMetrics metrics = run.metrics();
    return metrics.maxDrawdownPct() > 0
        ? metrics.cagrPct() / metrics.maxDrawdownPct()
        : metrics.cagrPct();
  }

  /**
   * Chains consecutive out-of-sample runs into one curve: each run's equity is rescaled to start
   * where the previous one ended. Trade P&L stays in each run's own rupees.
   */
  static SimulationResult stitch(List<SimulationResult> results, BigDecimal initialCapital) {
    if (results.isEmpty()) {
      throw new IllegalArgumentException("Nothing to stitch");
    }
    BigDecimal level = initialCapital;
    BigDecimal costs = BigDecimal.ZERO;
    List<EquityPoint> curve = new ArrayList<>();
    List<ClosedTrade> trades = new ArrayList<>();
    List<SkippedSignal> skipped = new ArrayList<>();
    for (SimulationResult result : results) {
      BigDecimal factor = level.divide(result.initialCapital(), 12, RoundingMode.HALF_UP);
      for (EquityPoint point : result.equityCurve()) {
        curve.add(
            new EquityPoint(
                point.date(),
                scale(point.equity(), factor),
                scale(point.cash(), factor),
                scale(point.invested(), factor),
                point.openPositions()));
      }
      level = scale(result.finalEquity(), factor);
      costs = costs.add(scale(result.totalCosts(), factor));
      trades.addAll(result.trades());
      skipped.addAll(result.skippedSignals());
    }
    return new SimulationResult(
        results.getFirst().startDate(),
        results.getLast().endDate(),
        initialCapital,
        level,
        costs,
        trades,
        curve,
        skipped);
  }

  public static SimulationResult stitchOutOfSample(
      List<WalkForwardFold> folds, BigDecimal initialCapital) {
    return stitch(folds.stream().map(fold -> fold.test().result()).toList(), initialCapital);
  }

  private static BigDecimal scale(BigDecimal value, BigDecimal factor) {
    return value.multiply(factor).setScale(2, RoundingMode.HALF_UP);
  }

  private static ParameterSet byName(List<ParameterSet> grid, String name) {
    return grid.stream()
        .filter(set -> set.name().equals(name))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Unknown parameter set " + name));
  }

  private static LocalDate min(LocalDate first, LocalDate second) {
    return first.isBefore(second) ? first : second;
  }

  private static List<String> notes(boolean selectionQualified, BacktestConfig backtest) {
    List<String> notes = new ArrayList<>();
    notes.add(
        String.format(
            "Selection: max Calmar on the training split only, requiring >= %d trades and"
                + " profit factor >= %.1f.",
            backtest.getMinTradesForSelection(), MIN_SELECTION_PROFIT_FACTOR));
    if (!selectionQualified) {
      notes.add(
          "No training run qualified; the highest Calmar run was carried forward regardless.");
    }
    return notes;
  }
}
