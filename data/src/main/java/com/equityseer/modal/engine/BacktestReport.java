package com.equityseer.modal.engine;

import java.util.List;

/**
 * Full backtest: every parameter set on the training split, the selected set on validation and
 * test, the default parameters on each split for reference, and the walk-forward folds with their
 * stitched out-of-sample metrics.
 */
public record BacktestReport(
    List<BacktestRun> trainingRuns,
    BacktestRun selectedTrain,
    BacktestRun validation,
    BacktestRun test,
    List<BacktestRun> defaultRuns,
    List<WalkForwardFold> walkForward,
    PerformanceMetrics walkForwardOutOfSample,
    List<String> notes) {

  public BacktestReport {
    trainingRuns = trainingRuns == null ? List.of() : List.copyOf(trainingRuns);
    defaultRuns = defaultRuns == null ? List.of() : List.copyOf(defaultRuns);
    walkForward = walkForward == null ? List.of() : List.copyOf(walkForward);
    notes = notes == null ? List.of() : List.copyOf(notes);
  }
}
