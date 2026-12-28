package com.equityseer.service.engine.backtest;

import com.equityseer.modal.engine.RegimeAssessment;
import com.equityseer.modal.engine.SignalEvaluation;
import com.equityseer.modal.engine.SimulationResult;
import com.equityseer.modal.engine.SkippedSignal;
import com.equityseer.modal.engine.TradeSignal;
import com.equityseer.type.TimeFrame;
import com.equityseer.util.CandleAggregator;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * How many universe stock-weeks survive each stage of signal generation, with reason counts
 * (numbers in reasons are replaced by #) and the reasons signals were not bought.
 */
public record SignalFunnel(
    long weeks,
    long stockWeeks,
    long setupActive,
    long passedGate,
    long withSignal,
    Map<String, Long> regimeWeeks,
    Map<String, Long> gateBlockers,
    Map<String, Long> strategyRejections,
    Map<String, Long> signalsByStrategy,
    Map<String, Long> skippedEntries) {

  public static SignalFunnel of(
      HistoricalMarket market,
      BacktestDataSet data,
      LocalDate from,
      LocalDate to,
      SimulationResult simulation) {
    Counter counter = new Counter();
    TreeSet<LocalDate> weekEnds = new TreeSet<>();
    market.tradingDays(from, to).forEach(day -> weekEnds.add(weekEnd(day)));
    for (LocalDate asOf : weekEnds) {
      RegimeAssessment regime = market.regime(asOf);
      counter.add(counter.regimeWeeks, regime == null ? "none" : String.valueOf(regime.regime()));
      for (String symbol : data.universe().membersAt(asOf)) {
        counter.stockWeeks++;
        market.evaluation(symbol, asOf, regime).ifPresent(counter::record);
      }
    }
    for (SkippedSignal skipped : simulation.skippedSignals()) {
      counter.add(counter.skipped, normalise(skipped.reason()));
    }
    return new SignalFunnel(
        weekEnds.size(),
        counter.stockWeeks,
        counter.setupActive,
        counter.passedGate,
        counter.withSignal,
        counter.regimeWeeks,
        counter.gate,
        counter.strategy,
        counter.signals,
        counter.skipped);
  }

  static String normalise(String reason) {
    return reason.replaceAll("-?\\d+(\\.\\d+)?", "#");
  }

  private static LocalDate weekEnd(LocalDate day) {
    return CandleAggregator.periodEnd(
        CandleAggregator.periodStart(day, TimeFrame.WEEKLY), TimeFrame.WEEKLY);
  }

  private static final class Counter {
    private long stockWeeks;
    private long setupActive;
    private long passedGate;
    private long withSignal;
    private final Map<String, Long> regimeWeeks = new TreeMap<>();
    private final Map<String, Long> gate = new TreeMap<>();
    private final Map<String, Long> strategy = new TreeMap<>();
    private final Map<String, Long> signals = new TreeMap<>();
    private final Map<String, Long> skipped = new TreeMap<>();

    void record(SignalEvaluation evaluation) {
      setupActive++;
      Optional<String> first = evaluation.reasons().stream().findFirst();
      boolean gateBlocked =
          evaluation.signals().isEmpty()
              && first.isPresent()
              && !first.get().matches("^[A-Z_]+: .*");
      if (gateBlocked) {
        evaluation.reasons().forEach(reason -> add(gate, normalise(reason)));
        return;
      }
      passedGate++;
      for (String reason : evaluation.reasons()) {
        int colon = reason.indexOf(": ");
        String type = reason.substring(0, colon);
        for (String part : reason.substring(colon + 2).split("; ")) {
          add(strategy, type + ": " + normalise(part));
        }
      }
      if (!evaluation.signals().isEmpty()) {
        withSignal++;
      }
      for (TradeSignal signal : evaluation.signals()) {
        add(signals, signal.strategy().name());
      }
    }

    void add(Map<String, Long> counts, String key) {
      counts.merge(key, 1L, Long::sum);
    }
  }

  /** Entries of {@code counts}, largest first, at most {@code limit}. */
  public static List<Map.Entry<String, Long>> top(Map<String, Long> counts, int limit) {
    return counts.entrySet().stream()
        .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
        .limit(limit)
        .toList();
  }
}
