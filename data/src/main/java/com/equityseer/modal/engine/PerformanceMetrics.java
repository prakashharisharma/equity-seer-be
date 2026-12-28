package com.equityseer.modal.engine;

import com.equityseer.type.engine.EntryStrategy;
import com.equityseer.type.engine.ResultClass;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Portfolio and trade metrics of one simulation, with the benchmark's buy-and-hold over the same
 * dates. Percentages are in percent; ratios are annualised from daily equity using 252 sessions.
 *
 * @param maxDrawdownDays longest peak-to-recovery period in calendar days
 * @param exposurePct average invested value as a share of equity
 * @param profitFactor gross profits / gross losses of net trade P&L (infinite with no losses)
 */
public record PerformanceMetrics(
    LocalDate start,
    LocalDate end,
    BigDecimal initialCapital,
    BigDecimal finalEquity,
    double totalReturnPct,
    double cagrPct,
    double maxDrawdownPct,
    long maxDrawdownDays,
    double annualVolatilityPct,
    double sharpe,
    double sortino,
    double calmar,
    int trades,
    double winRatePct,
    double averageWinR,
    double averageLossR,
    double expectancyR,
    double profitFactor,
    double payoffRatio,
    double averageHoldingDays,
    int maxConsecutiveLosses,
    double exposurePct,
    BigDecimal totalCosts,
    double benchmarkCagrPct,
    double benchmarkMaxDrawdownPct,
    Map<Integer, Double> yearlyReturnsPct,
    Map<EntryStrategy, StrategyStats> byStrategy,
    ResultClass classification,
    List<String> classificationReasons) {

  public PerformanceMetrics {
    yearlyReturnsPct = yearlyReturnsPct == null ? Map.of() : Map.copyOf(yearlyReturnsPct);
    byStrategy = byStrategy == null ? Map.of() : Map.copyOf(byStrategy);
    classificationReasons =
        classificationReasons == null ? List.of() : List.copyOf(classificationReasons);
  }
}
