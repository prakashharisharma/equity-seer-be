package com.equityseer.modal.engine;

import java.time.LocalDate;

/** One simulation over a date window with a named parameter set. */
public record BacktestRun(
    String label,
    String parameterSet,
    LocalDate from,
    LocalDate to,
    SimulationResult result,
    PerformanceMetrics metrics) {}
