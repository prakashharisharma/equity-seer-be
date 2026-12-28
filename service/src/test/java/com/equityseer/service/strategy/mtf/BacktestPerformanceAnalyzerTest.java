package com.equityseer.service.strategy.mtf;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class BacktestPerformanceAnalyzerTest {

  @Test
  void metrics_computeReturnDrawdownAndTradeStats() {
    List<EquityPoint> curve =
        List.of(
            point(LocalDate.of(2020, 1, 31), 100, 50),
            point(LocalDate.of(2020, 2, 29), 120, 60),
            point(LocalDate.of(2020, 3, 31), 90, 40),
            point(LocalDate.of(2021, 1, 31), 110, 50));
    ClosedTrade win =
        ClosedTrade.builder()
            .pnl(20)
            .holdingMonths(2)
            .strategies(java.util.EnumSet.noneOf(com.equityseer.type.MonthlyEntryStrategy.class))
            .build();
    ClosedTrade loss =
        ClosedTrade.builder()
            .pnl(-10)
            .holdingMonths(1)
            .strategies(java.util.EnumSet.noneOf(com.equityseer.type.MonthlyEntryStrategy.class))
            .build();
    PerformanceMetrics metrics =
        new BacktestPerformanceAnalyzer().analyze(100, curve, List.of(win, loss), 100, 110);
    assertThat(metrics.getTotalReturn()).isEqualTo(0.10);
    assertThat(metrics.getMaxDrawdown()).isGreaterThan(0.0);
    assertThat(metrics.getWinRate()).isEqualTo(0.5);
    assertThat(metrics.getTotalTrades()).isEqualTo(2);
    assertThat(metrics.getBenchmarkTotalReturn()).isEqualTo(0.10);
  }

  private static EquityPoint point(LocalDate date, double equity, double invested) {
    return EquityPoint.builder()
        .date(date)
        .equity(equity)
        .invested(invested)
        .cash(equity - invested)
        .build();
  }
}
