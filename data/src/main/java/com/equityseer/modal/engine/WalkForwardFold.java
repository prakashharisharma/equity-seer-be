package com.equityseer.modal.engine;

/** One walk-forward step: parameters chosen on the training window, then run on the test window. */
public record WalkForwardFold(int index, BacktestRun bestTrain, BacktestRun test) {}
