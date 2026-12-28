package com.equityseer.service.engine.backtest;

import static com.equityseer.service.engine.EngineTestData.candle;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.equityseer.config.engine.BacktestConfig;
import com.equityseer.modal.engine.ClosedTrade;
import com.equityseer.modal.engine.EquityPoint;
import com.equityseer.modal.engine.PerformanceMetrics;
import com.equityseer.modal.engine.SimulationResult;
import com.equityseer.service.engine.series.PointInTimeSeries;
import com.equityseer.type.engine.EntryStrategy;
import com.equityseer.type.engine.ExitReason;
import com.equityseer.type.engine.ResultClass;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class PerformanceAnalyzerTest {

  private static final LocalDate START = LocalDate.of(2024, 1, 1);
  private final BacktestConfig config = BacktestConfig.builder().build();

  @Test
  void cagrAnnualisesOverCalendarDays() {
    assertThat(PerformanceAnalyzer.cagrPct(100, 121, START, START.plusDays(731)))
        .isCloseTo(10.0, within(0.05));
    assertThat(PerformanceAnalyzer.cagrPct(100, 121, START, START)).isZero();
  }

  @Test
  void drawdownMeasuresDepthAndTimeBelowPeak() {
    List<EquityPoint> curve =
        List.of(
            point(START, 100),
            point(START.plusDays(10), 110),
            point(START.plusDays(20), 88),
            point(START.plusDays(40), 105),
            point(START.plusDays(50), 111));

    PerformanceAnalyzer.Drawdown drawdown = PerformanceAnalyzer.drawdown(curve, 100);

    assertThat(drawdown.maxPct()).isCloseTo(20.0, within(1e-9));
    assertThat(drawdown.maxDays()).isEqualTo(30);
  }

  @Test
  void yearlyReturnsChainFromInitialCapital() {
    List<EquityPoint> curve =
        List.of(
            point(LocalDate.of(2024, 6, 1), 105),
            point(LocalDate.of(2024, 12, 31), 110),
            point(LocalDate.of(2025, 12, 31), 99));

    assertThat(PerformanceAnalyzer.yearlyReturnsPct(curve, 100))
        .hasEntrySatisfying(2024, value -> assertThat(value).isCloseTo(10.0, within(1e-9)))
        .hasEntrySatisfying(2025, value -> assertThat(value).isCloseTo(-10.0, within(1e-9)));
  }

  @Test
  void profitFactorIsInfiniteWithoutLosses() {
    assertThat(PerformanceAnalyzer.TradeSummary.profitFactor(List.of(trade(500, 1.0, 1))))
        .isInfinite();
    assertThat(
            PerformanceAnalyzer.TradeSummary.profitFactor(
                List.of(trade(300, 1.5, 1), trade(-200, -1.0, 2))))
        .isCloseTo(1.5, within(1e-9));
  }

  @Test
  void tradeSummaryCountsLossStreaksInExitOrder() {
    PerformanceAnalyzer.TradeSummary summary =
        PerformanceAnalyzer.TradeSummary.of(
            List.of(
                trade(-100, -1.0, 3),
                trade(400, 2.0, 1),
                trade(-100, -1.0, 2),
                trade(200, 1.0, 4)));

    assertThat(summary.count()).isEqualTo(4);
    assertThat(summary.winRatePct()).isEqualTo(50.0);
    assertThat(summary.maxConsecutiveLosses()).isEqualTo(2);
    assertThat(summary.averageWinR()).isEqualTo(1.5);
    assertThat(summary.averageLossR()).isEqualTo(-1.0);
    assertThat(summary.payoffRatio()).isEqualTo(1.5);
    assertThat(summary.expectancyR()).isEqualTo(0.25);
  }

  @Test
  void classifiesAgainstTargetsAndBenchmark() {
    assertThat(PerformanceAnalyzer.classify(22, 12, 1.8, 10, config).result())
        .isEqualTo(ResultClass.A);
    assertThat(PerformanceAnalyzer.classify(15, 18, 1.3, 10, config).result())
        .isEqualTo(ResultClass.B);
    assertThat(PerformanceAnalyzer.classify(15, 18, 1.3, 16, config).result())
        .isEqualTo(ResultClass.C);
    assertThat(PerformanceAnalyzer.classify(25, 10, 1.1, 10, config).result())
        .isEqualTo(ResultClass.C);
  }

  @Test
  void analyzeCombinesCurveTradesAndBenchmark() {
    LocalDate end = START.plusDays(366);
    PointInTimeSeries benchmark =
        PointInTimeSeries.of(
            "NIFTYBEES",
            List.of(candle(START, 100, 100, 100, 100, 1), candle(end, 110, 110, 110, 110, 1)));
    SimulationResult result =
        new SimulationResult(
            START,
            end,
            new BigDecimal("1000"),
            new BigDecimal("1300"),
            new BigDecimal("12"),
            List.of(trade(300, 3.0, 10)),
            List.of(point(START, 1000), point(START.plusDays(100), 900), point(end, 1300)),
            List.of());

    PerformanceMetrics metrics = new PerformanceAnalyzer().analyze(result, benchmark, config);

    assertThat(metrics.totalReturnPct()).isCloseTo(30.0, within(1e-9));
    assertThat(metrics.cagrPct()).isCloseTo(30.0, within(0.1));
    assertThat(metrics.maxDrawdownPct()).isCloseTo(10.0, within(1e-9));
    assertThat(metrics.benchmarkCagrPct()).isCloseTo(10.0, within(0.1));
    assertThat(metrics.trades()).isEqualTo(1);
    assertThat(metrics.byStrategy()).containsOnlyKeys(EntryStrategy.BREAKOUT);
    assertThat(metrics.classification()).isEqualTo(ResultClass.A);
  }

  private static EquityPoint point(LocalDate date, double equity) {
    BigDecimal value = BigDecimal.valueOf(equity);
    return new EquityPoint(date, value, value, BigDecimal.ZERO, 0);
  }

  private static ClosedTrade trade(double netPnl, double r, int exitDay) {
    return new ClosedTrade(
        "TEST",
        EntryStrategy.BREAKOUT,
        START,
        80,
        START.plusDays(1),
        START.plusDays(exitDay + 1),
        new BigDecimal("100"),
        new BigDecimal("90"),
        10,
        BigDecimal.valueOf(netPnl),
        BigDecimal.ZERO,
        BigDecimal.valueOf(netPnl),
        r,
        exitDay,
        ExitReason.TRAILING_STOP,
        List.of());
  }
}
