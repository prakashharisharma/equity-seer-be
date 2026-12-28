package com.equityseer.modal.engine;

import java.math.BigDecimal;

/** Trade statistics for one entry strategy (or all trades). */
public record StrategyStats(
    int trades,
    double winRatePct,
    double profitFactor,
    double averageR,
    double averageHoldingDays,
    BigDecimal netPnl) {}
