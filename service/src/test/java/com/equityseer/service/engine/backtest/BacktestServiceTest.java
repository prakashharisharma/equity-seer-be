package com.equityseer.service.engine.backtest;

import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.config.engine.BacktestConfig;
import com.equityseer.modal.engine.BacktestRun;
import com.equityseer.modal.engine.EquityPoint;
import com.equityseer.modal.engine.PerformanceMetrics;
import com.equityseer.modal.engine.SimulationResult;
import com.equityseer.type.engine.ResultClass;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BacktestServiceTest {

  private static final LocalDate START = LocalDate.of(2024, 1, 1);
  private final BacktestConfig config = BacktestConfig.builder().minTradesForSelection(20).build();

  @Test
  void selectsHighestCalmarAmongQualifiedRuns() {
    List<BacktestRun> runs =
        List.of(
            run("few-trades", 40, 10, 2.0, 5),
            run("losing", 30, 5, 0.9, 50),
            run("steady", 20, 10, 1.4, 50),
            run("better", 30, 10, 1.3, 50));

    assertThat(BacktestService.select(runs, config))
        .get()
        .extracting(BacktestRun::parameterSet)
        .isEqualTo("better");
  }

  @Test
  void fallsBackToHighestCalmarWhenNothingQualifies() {
    List<BacktestRun> runs = List.of(run("a", 10, 10, 0.8, 50), run("b", 40, 10, 2.0, 5));

    assertThat(BacktestService.select(runs, config)).isEmpty();
    assertThat(BacktestService.selectOrBest(runs, config).parameterSet()).isEqualTo("b");
  }

  @Test
  void stitchChainsEquityAcrossFolds() {
    SimulationResult first =
        result(START, List.of(point(START, 1000), point(START.plusDays(1), 1100)), 1100);
    SimulationResult second =
        result(
            START.plusDays(2),
            List.of(point(START.plusDays(2), 900), point(START.plusDays(3), 1200)),
            1200);

    SimulationResult stitched =
        BacktestService.stitch(List.of(first, second), new BigDecimal("1000"));

    assertThat(stitched.equityCurve())
        .extracting(point -> point.equity().doubleValue())
        .containsExactly(1000.0, 1100.0, 990.0, 1320.0);
    assertThat(stitched.finalEquity()).isEqualByComparingTo("1320");
    assertThat(stitched.startDate()).isEqualTo(START);
    assertThat(stitched.endDate()).isEqualTo(START.plusDays(3));
  }

  private static SimulationResult result(
      LocalDate start, List<EquityPoint> curve, double finalEquity) {
    return new SimulationResult(
        start,
        curve.getLast().date(),
        new BigDecimal("1000"),
        BigDecimal.valueOf(finalEquity),
        BigDecimal.ZERO,
        List.of(),
        curve,
        List.of());
  }

  private static EquityPoint point(LocalDate date, double equity) {
    BigDecimal value = BigDecimal.valueOf(equity);
    return new EquityPoint(date, value, value, BigDecimal.ZERO, 0);
  }

  private static BacktestRun run(
      String name, double cagr, double drawdown, double profitFactor, int trades) {
    PerformanceMetrics metrics =
        new PerformanceMetrics(
            START,
            START.plusYears(1),
            BigDecimal.ONE,
            BigDecimal.ONE,
            0,
            cagr,
            drawdown,
            0,
            0,
            0,
            0,
            0,
            trades,
            0,
            0,
            0,
            0,
            profitFactor,
            0,
            0,
            0,
            0,
            BigDecimal.ZERO,
            0,
            0,
            Map.of(),
            Map.of(),
            ResultClass.C,
            List.of());
    return new BacktestRun("train", name, START, START.plusYears(1), null, metrics);
  }
}
