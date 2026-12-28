package com.equityseer.service.engine.backtest;

import com.equityseer.config.engine.EngineConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.IndicatorValues;
import com.equityseer.modal.engine.MultiTimeframeSnapshot;
import com.equityseer.modal.engine.RegimeAssessment;
import com.equityseer.modal.engine.SignalEvaluation;
import com.equityseer.modal.engine.TradeSignal;
import com.equityseer.modal.engine.WeeklyDecision;
import com.equityseer.service.engine.MultiTimeframeAnalysisService;
import com.equityseer.service.engine.filter.MarketRegimeService;
import com.equityseer.service.engine.indicator.IndicatorSnapshotService;
import com.equityseer.service.engine.portfolio.SimulationMarket;
import com.equityseer.service.engine.series.PointInTimeSeries;
import com.equityseer.service.engine.signal.SignalService;
import com.equityseer.type.TimeFrame;
import com.equityseer.util.CandleAggregator;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Simulation market over loaded history. Weekly decisions evaluate the universe members of that
 * date (excluding held symbols) with only candles completed by the weekly close, and return each
 * symbol's best signal, highest score first.
 */
public final class HistoricalMarket implements SimulationMarket {

  private static final Comparator<TradeSignal> BEST_FIRST =
      Comparator.comparingDouble((TradeSignal signal) -> signal.score().total())
          .reversed()
          .thenComparing(TradeSignal::symbol);

  private final BacktestDataSet data;
  private final EngineConfig config;
  private final MultiTimeframeAnalysisService analysisService;
  private final MarketRegimeService marketRegimeService;
  private final SignalService signalService;
  private final IndicatorSnapshotService indicatorSnapshotService;

  public HistoricalMarket(
      BacktestDataSet data,
      EngineConfig config,
      MultiTimeframeAnalysisService analysisService,
      MarketRegimeService marketRegimeService,
      SignalService signalService,
      IndicatorSnapshotService indicatorSnapshotService) {
    this.data = data;
    this.config = config;
    this.analysisService = analysisService;
    this.marketRegimeService = marketRegimeService;
    this.signalService = signalService;
    this.indicatorSnapshotService = indicatorSnapshotService;
  }

  @Override
  public List<LocalDate> tradingDays(LocalDate from, LocalDate to) {
    return data.benchmark().dailyChronological().stream()
        .map(StockOHLCV::getDate)
        .filter(date -> !date.isBefore(from) && !date.isAfter(to))
        .toList();
  }

  @Override
  public Optional<StockOHLCV> session(String symbol, LocalDate date) {
    return data.stock(symbol).flatMap(series -> series.sessionOn(date));
  }

  @Override
  public WeeklyDecision weeklyDecision(LocalDate asOf, Set<String> heldSymbols) {
    RegimeAssessment regime = regime(asOf);
    List<TradeSignal> signals =
        data.universe().membersAt(asOf).parallelStream()
            .filter(symbol -> !heldSymbols.contains(symbol))
            .map(symbol -> bestSignal(symbol, asOf, regime))
            .flatMap(Optional::stream)
            .sorted(BEST_FIRST)
            .toList();
    return new WeeklyDecision(asOf, regime, signals);
  }

  @Override
  public Optional<IndicatorValues> weeklyIndicators(String symbol, LocalDate asOf) {
    Optional<PointInTimeSeries> series = data.stock(symbol);
    if (series.isEmpty()) {
      return Optional.empty();
    }
    List<StockOHLCV> latest = series.get().completed(TimeFrame.WEEKLY, asOf, 1);
    if (latest.isEmpty()
        || !CandleAggregator.periodEnd(latest.get(0).getDate(), TimeFrame.WEEKLY).equals(asOf)) {
      return Optional.empty();
    }
    return Optional.ofNullable(
        indicatorSnapshotService
            .forSeries(series.get(), TimeFrame.WEEKLY, config.getIndicators())
            .at(latest.get(0).getDate()));
  }

  public RegimeAssessment regime(LocalDate asOf) {
    return data.regime(asOf, () -> marketRegimeService.assess(data.benchmark(), asOf, config));
  }

  /** Signal evaluation of a symbol at a weekly close; empty when it has no active monthly setup. */
  public Optional<SignalEvaluation> evaluation(
      String symbol, LocalDate asOf, RegimeAssessment regime) {
    return data.snapshot(symbol, asOf, () -> snapshot(symbol, asOf))
        .map(snapshot -> signalService.evaluate(snapshot, regime, config));
  }

  private Optional<TradeSignal> bestSignal(String symbol, LocalDate asOf, RegimeAssessment regime) {
    return evaluation(symbol, asOf, regime)
        .flatMap(evaluation -> evaluation.signals().stream().findFirst());
  }

  private Optional<MultiTimeframeSnapshot> snapshot(String symbol, LocalDate asOf) {
    Optional<PointInTimeSeries> stock = data.stock(symbol);
    if (stock.isEmpty() || stock.get().isEmpty()) {
      return Optional.empty();
    }
    if (config.getEntry().isRequireMonthlySetup()
        && !analysisService.hasActiveSetup(stock.get(), asOf, config)) {
      return Optional.empty();
    }
    return Optional.of(analysisService.analyze(stock.get(), data.benchmark(), asOf, config));
  }
}
