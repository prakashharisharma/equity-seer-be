package com.equityseer.service.engine.backtest;

import com.equityseer.modal.engine.MultiTimeframeSnapshot;
import com.equityseer.modal.engine.RegimeAssessment;
import com.equityseer.service.engine.series.PointInTimeSeries;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Loaded histories for a backtest plus memoised weekly snapshots and regimes. The memo is only
 * valid while the analysis settings (indicators, zones, trend, monthly setup, universe, regime and
 * the monthly-setup requirement) stay fixed; parameter sets may vary entry thresholds, risk, exits
 * and costs.
 */
public final class BacktestDataSet {

  private final UniverseSchedule universe;
  private final PointInTimeSeries benchmark;
  private final Map<String, PointInTimeSeries> stocks;
  private final Map<String, Optional<MultiTimeframeSnapshot>> snapshots = new ConcurrentHashMap<>();
  private final Map<LocalDate, RegimeAssessment> regimes = new ConcurrentHashMap<>();

  public BacktestDataSet(
      UniverseSchedule universe,
      PointInTimeSeries benchmark,
      Map<String, PointInTimeSeries> stocks) {
    this.universe = universe;
    this.benchmark = benchmark;
    this.stocks = Map.copyOf(stocks);
  }

  public UniverseSchedule universe() {
    return universe;
  }

  public PointInTimeSeries benchmark() {
    return benchmark;
  }

  public Optional<PointInTimeSeries> stock(String symbol) {
    return Optional.ofNullable(stocks.get(symbol));
  }

  public int stockCount() {
    return stocks.size();
  }

  Optional<MultiTimeframeSnapshot> snapshot(
      String symbol, LocalDate asOf, Supplier<Optional<MultiTimeframeSnapshot>> supplier) {
    return snapshots.computeIfAbsent(symbol + "|" + asOf, ignored -> supplier.get());
  }

  RegimeAssessment regime(LocalDate asOf, Supplier<RegimeAssessment> supplier) {
    return regimes.computeIfAbsent(asOf, ignored -> supplier.get());
  }
}
