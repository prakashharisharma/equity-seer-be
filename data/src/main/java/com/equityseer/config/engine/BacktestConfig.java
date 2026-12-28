package com.equityseer.config.engine;

import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Backtest period, chronological train/validation/test split, walk-forward windows and the
 * performance targets used to classify results. Parameters are only ever selected on a training
 * window; validation, test and walk-forward test windows are evaluated out of sample.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class BacktestConfig {

  @Builder.Default private LocalDate start = LocalDate.of(2022, 1, 1);
  @Builder.Default private LocalDate end = LocalDate.of(2026, 12, 24);
  @Builder.Default private LocalDate validationStart = LocalDate.of(2025, 1, 1);
  @Builder.Default private LocalDate testStart = LocalDate.of(2026, 1, 1);

  @Builder.Default private int walkForwardTrainMonths = 24;
  @Builder.Default private int walkForwardTestMonths = 6;
  @Builder.Default private int walkForwardStepMonths = 6;

  @Builder.Default private BigDecimal initialCapital = new BigDecimal("1000000");
  @Builder.Default private double riskFreeRatePct = 6.5;

  /** Selection on a training window ignores parameter sets with fewer trades than this. */
  @Builder.Default private int minTradesForSelection = 20;

  @Builder.Default private double targetCagrPct = 20.0;
  @Builder.Default private double targetMaxDrawdownPct = 15.0;
  @Builder.Default private double targetProfitFactor = 1.5;

  /** Minimum profit factor for a B (positive but below target) classification. */
  @Builder.Default private double minProfitFactorForB = 1.2;

  /** Trailing turnover sessions a symbol needs in the ranking window to be ranked. */
  @Builder.Default private int minRankingSessions = 100;

  public static BacktestConfig defaults() {
    return BacktestConfig.builder().build();
  }
}
