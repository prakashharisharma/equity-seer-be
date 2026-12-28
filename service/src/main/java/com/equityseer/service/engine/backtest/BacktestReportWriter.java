package com.equityseer.service.engine.backtest;

import com.equityseer.modal.engine.BacktestReport;
import com.equityseer.modal.engine.BacktestRun;
import com.equityseer.modal.engine.ClosedTrade;
import com.equityseer.modal.engine.EquityPoint;
import com.equityseer.modal.engine.PerformanceMetrics;
import com.equityseer.modal.engine.SimulationResult;
import com.equityseer.modal.engine.StrategyStats;
import com.equityseer.modal.engine.WalkForwardFold;
import com.equityseer.type.engine.EntryStrategy;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.experimental.UtilityClass;

/** Writes a backtest report as Markdown plus trade and equity CSV files. */
@UtilityClass
public class BacktestReportWriter {

  private static final String METRICS_HEADER =
      "| Run | Parameters | From | To | CAGR % | Max DD % | DD days | PF | Trades | Win % | "
          + "Exp. R | Sharpe | Sortino | Calmar | Exposure % | Costs | Bench CAGR % | Bench DD % "
          + "| Class |";
  private static final String METRICS_RULE =
      "|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|";

  public static void write(
      BacktestReport report, SignalFunnel funnel, Path directory, List<String> header) {
    try {
      Files.createDirectories(directory);
      StringBuilder summary = new StringBuilder(summary(report, header));
      funnel(summary, funnel);
      Files.writeString(directory.resolve("summary.md"), summary);
      writeTrades(directory.resolve("trades-test.csv"), report.test().result());
      writeTrades(directory.resolve("trades-default-full.csv"), defaultFull(report).result());
      writeEquity(directory.resolve("equity-default-full.csv"), defaultFull(report).result());
      SimulationResult stitched =
          BacktestService.stitchOutOfSample(
              report.walkForward(), report.walkForwardOutOfSample().initialCapital());
      writeTrades(directory.resolve("trades-walkforward-oos.csv"), stitched);
      writeEquity(directory.resolve("equity-walkforward-oos.csv"), stitched);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  static String summary(BacktestReport report, List<String> header) {
    StringBuilder out = new StringBuilder("# Engine backtest\n\n");
    header.forEach(line -> out.append("- ").append(line).append('\n'));
    report.notes().forEach(line -> out.append("- ").append(line).append('\n'));
    out.append("\n## Selected parameters: train / validation / test\n\n");
    table(out, List.of(report.selectedTrain(), report.validation(), report.test()));
    classification(out, "Test split", report.test().metrics());
    out.append("\n## Default parameters on each split\n\n");
    table(out, report.defaultRuns());
    classification(out, "Default full window", defaultFull(report).metrics());
    out.append("\n## Walk-forward\n\n");
    List<BacktestRun> foldRuns = new ArrayList<>();
    for (WalkForwardFold fold : report.walkForward()) {
      foldRuns.add(fold.bestTrain());
      foldRuns.add(fold.test());
    }
    table(out, foldRuns);
    out.append("\n### Stitched walk-forward out-of-sample\n\n");
    metricsTable(out, List.of(row("wf-oos", "per fold", report.walkForwardOutOfSample())));
    classification(out, "Walk-forward out-of-sample", report.walkForwardOutOfSample());
    yearly(out, report.walkForwardOutOfSample());
    strategies(out, "Walk-forward out-of-sample", report.walkForwardOutOfSample());
    strategies(out, "Default full window", defaultFull(report).metrics());
    out.append("\n## Training grid (selection input)\n\n");
    table(out, report.trainingRuns());
    return out.toString();
  }

  static void funnel(StringBuilder out, SignalFunnel funnel) {
    out.append("\n## Signal funnel (default parameters, full window)\n\n");
    out.append(
        String.format(
            "- %d weekly closes, %d universe stock-weeks%n- Monthly setup ACTIVE: %d%n"
                + "- Passed yearly/quarterly/universe/history gate: %d%n"
                + "- Produced at least one signal: %d%n",
            funnel.weeks(),
            funnel.stockWeeks(),
            funnel.setupActive(),
            funnel.passedGate(),
            funnel.withSignal()));
    counts(out, "Regime weeks", funnel.regimeWeeks(), 10);
    counts(out, "Signals by strategy", funnel.signalsByStrategy(), 10);
    counts(out, "Gate blockers (setup-active stock-weeks)", funnel.gateBlockers(), 15);
    counts(out, "Strategy rejections (gate passed)", funnel.strategyRejections(), 25);
    counts(out, "Signals not bought", funnel.skippedEntries(), 15);
  }

  private static void counts(StringBuilder out, String title, Map<String, Long> counts, int limit) {
    out.append("\n| ").append(title).append(" | Count |\n|---|---|\n");
    for (Map.Entry<String, Long> entry : SignalFunnel.top(counts, limit)) {
      out.append("| ")
          .append(entry.getKey().replace("|", "/"))
          .append(" | ")
          .append(entry.getValue())
          .append(" |\n");
    }
  }

  private static BacktestRun defaultFull(BacktestReport report) {
    return report.defaultRuns().getLast();
  }

  private static void table(StringBuilder out, List<BacktestRun> runs) {
    metricsTable(
        out,
        runs.stream().map(run -> row(run.label(), run.parameterSet(), run.metrics())).toList());
  }

  private static void metricsTable(StringBuilder out, List<String> rows) {
    out.append(METRICS_HEADER).append('\n').append(METRICS_RULE).append('\n');
    rows.forEach(row -> out.append(row).append('\n'));
  }

  private static String row(String label, String parameters, PerformanceMetrics m) {
    return String.format(
        "| %s | %s | %s | %s | %.2f | %.2f | %d | %.2f | %d | %.1f | %.2f | %.2f | %.2f | %.2f | "
            + "%.1f | %.0f | %.2f | %.2f | %s |",
        label,
        parameters,
        m.start(),
        m.end(),
        m.cagrPct(),
        m.maxDrawdownPct(),
        m.maxDrawdownDays(),
        m.profitFactor(),
        m.trades(),
        m.winRatePct(),
        m.expectancyR(),
        m.sharpe(),
        m.sortino(),
        m.calmar(),
        m.exposurePct(),
        m.totalCosts().doubleValue(),
        m.benchmarkCagrPct(),
        m.benchmarkMaxDrawdownPct(),
        m.classification());
  }

  private static void classification(StringBuilder out, String title, PerformanceMetrics m) {
    out.append("\n**").append(title).append(": class ").append(m.classification()).append("**\n\n");
    m.classificationReasons().forEach(reason -> out.append("- ").append(reason).append('\n'));
    out.append(
        String.format(
            "- Total return %.2f%%, volatility %.2f%%, avg win %.2fR, avg loss %.2fR, payoff %.2f,"
                + " avg holding %.1f days, max consecutive losses %d%n",
            m.totalReturnPct(),
            m.annualVolatilityPct(),
            m.averageWinR(),
            m.averageLossR(),
            m.payoffRatio(),
            m.averageHoldingDays(),
            m.maxConsecutiveLosses()));
  }

  private static void yearly(StringBuilder out, PerformanceMetrics m) {
    out.append("\n| Year | Return % |\n|---|---|\n");
    for (Map.Entry<Integer, Double> entry : m.yearlyReturnsPct().entrySet()) {
      out.append(String.format("| %d | %.2f |%n", entry.getKey(), entry.getValue()));
    }
  }

  private static void strategies(StringBuilder out, String title, PerformanceMetrics m) {
    out.append("\n### By strategy: ").append(title).append("\n\n");
    out.append("| Strategy | Trades | Win % | PF | Avg R | Avg days | Net P&L |\n");
    out.append("|---|---|---|---|---|---|---|\n");
    for (Map.Entry<EntryStrategy, StrategyStats> entry : m.byStrategy().entrySet()) {
      StrategyStats s = entry.getValue();
      out.append(
          String.format(
              "| %s | %d | %.1f | %.2f | %.2f | %.1f | %.0f |%n",
              entry.getKey(),
              s.trades(),
              s.winRatePct(),
              s.profitFactor(),
              s.averageR(),
              s.averageHoldingDays(),
              s.netPnl().doubleValue()));
    }
  }

  private static void writeTrades(Path file, SimulationResult result) throws IOException {
    List<String> lines = new ArrayList<>();
    lines.add(
        "symbol,strategy,signalDate,score,entryDate,exitDate,entryPrice,initialStop,quantity,"
            + "grossPnl,costs,netPnl,rMultiple,holdingDays,exitReason");
    for (ClosedTrade t : result.trades()) {
      lines.add(
          String.join(
              ",",
              t.symbol(),
              t.strategy().name(),
              t.signalDate().toString(),
              String.format("%.1f", t.signalScore()),
              t.entryDate().toString(),
              t.exitDate().toString(),
              t.entryPrice().toPlainString(),
              t.initialStop().toPlainString(),
              Long.toString(t.quantity()),
              t.grossPnl().toPlainString(),
              t.costs().toPlainString(),
              t.netPnl().toPlainString(),
              String.format("%.3f", t.rMultiple()),
              Long.toString(t.holdingDays()),
              t.exitReason().name()));
    }
    Files.write(file, lines);
  }

  private static void writeEquity(Path file, SimulationResult result) throws IOException {
    List<String> lines = new ArrayList<>();
    lines.add("date,equity,cash,invested,openPositions");
    for (EquityPoint p : result.equityCurve()) {
      lines.add(
          String.join(
              ",",
              p.date().toString(),
              p.equity().toPlainString(),
              p.cash().toPlainString(),
              p.invested().toPlainString(),
              Integer.toString(p.openPositions())));
    }
    Files.write(file, lines);
  }
}
