package com.equityseer.service.engine;

import com.equityseer.config.engine.EngineConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.IndicatorValues;
import com.equityseer.modal.engine.MonthlySetup;
import com.equityseer.modal.engine.MultiTimeframeSnapshot;
import com.equityseer.modal.engine.PriceZone;
import com.equityseer.modal.engine.RelativeStrength;
import com.equityseer.modal.engine.TrendAssessment;
import com.equityseer.modal.engine.UniverseCheck;
import com.equityseer.service.engine.filter.MonthlySetupService;
import com.equityseer.service.engine.filter.RelativeStrengthService;
import com.equityseer.service.engine.filter.TrendFilterService;
import com.equityseer.service.engine.filter.UniverseFilterService;
import com.equityseer.service.engine.indicator.IndicatorSeries;
import com.equityseer.service.engine.indicator.IndicatorSnapshotService;
import com.equityseer.service.engine.series.PointInTimeSeries;
import com.equityseer.service.engine.zone.SupportResistanceService;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.type.TimeFrame;
import com.equityseer.type.engine.SetupStatus;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Assembles the yearly, quarterly, monthly and weekly view of one stock at a weekly close. */
@Service
@RequiredArgsConstructor
public class MultiTimeframeAnalysisService {

  private static final List<TimeFrame> ZONE_TIMEFRAMES =
      List.of(TimeFrame.YEARLY, TimeFrame.QUARTERLY, TimeFrame.MONTHLY, TimeFrame.WEEKLY);
  private static final int SETUP_MONTHS = 4;

  private final StockOHLCVService stockOHLCVService;
  private final IndicatorSnapshotService indicatorSnapshotService;
  private final SupportResistanceService supportResistanceService;
  private final TrendFilterService trendFilterService;
  private final MonthlySetupService monthlySetupService;
  private final RelativeStrengthService relativeStrengthService;
  private final UniverseFilterService universeFilterService;

  /** Loads enough daily history ending at {@code upTo} for every timeframe's indicators. */
  public PointInTimeSeries load(String symbol, LocalDate upTo, EngineConfig config) {
    LocalDate from = upTo.minusYears(config.getHistoryYears());
    return PointInTimeSeries.of(
        symbol, stockOHLCVService.findBySymbolAndDateRange(symbol, from, upTo));
  }

  /**
   * Snapshot at the weekly close {@code asOf}. Only candles completed on or before {@code asOf} are
   * used, even when {@code stock} holds later history.
   *
   * @param benchmark relative-strength benchmark, or null to skip relative strength
   */
  public MultiTimeframeSnapshot analyze(
      PointInTimeSeries stock, PointInTimeSeries benchmark, LocalDate asOf, EngineConfig config) {
    UniverseCheck universe = universeFilterService.check(stock, asOf, config.getUniverse());
    TrendAssessment yearly =
        trendFilterService.yearly(
            stock.completed(TimeFrame.YEARLY, asOf),
            indicators(stock, TimeFrame.YEARLY, config),
            config.getTrend());
    TrendAssessment quarterly =
        trendFilterService.quarterly(
            stock.completed(TimeFrame.QUARTERLY, asOf),
            indicators(stock, TimeFrame.QUARTERLY, config),
            config.getTrend());
    List<StockOHLCV> months = stock.completed(TimeFrame.MONTHLY, asOf);
    List<StockOHLCV> weeks = stock.completed(TimeFrame.WEEKLY, asOf);
    IndicatorSeries monthlySeries = indicators(stock, TimeFrame.MONTHLY, config);
    IndicatorSeries weeklySeries = indicators(stock, TimeFrame.WEEKLY, config);
    Optional<MonthlySetup> setup =
        monthlySetupService.latestBullishSetup(
            months, monthlySeries, config.getMonthlySetup(), asOf);
    SetupStatus setupStatus =
        setup
            .map(s -> monthlySetupService.status(s, weeks, asOf, config.getMonthlySetup()))
            .orElse(null);
    RelativeStrength relativeStrength =
        benchmark == null
            ? null
            : relativeStrengthService.calculate(
                stock, benchmark, asOf, config.getRegime().getRelativeStrengthLookbackWeeks());
    return new MultiTimeframeSnapshot(
        stock.symbol(),
        asOf,
        universe,
        yearly,
        quarterly,
        setup.orElse(null),
        setupStatus,
        valueAt(weeklySeries, weeks, 0),
        valueAt(weeklySeries, weeks, 1),
        valueAt(monthlySeries, months, 0),
        zones(stock, asOf, config),
        relativeStrength);
  }

  /**
   * Whether a bullish monthly setup is ACTIVE at {@code asOf}; a cheap pre-check equivalent to the
   * setup part of {@link #analyze}.
   */
  public boolean hasActiveSetup(PointInTimeSeries stock, LocalDate asOf, EngineConfig config) {
    List<StockOHLCV> months = stock.completed(TimeFrame.MONTHLY, asOf, SETUP_MONTHS);
    Optional<MonthlySetup> setup =
        monthlySetupService.latestBullishSetup(
            months, indicators(stock, TimeFrame.MONTHLY, config), config.getMonthlySetup(), asOf);
    if (setup.isEmpty()) {
      return false;
    }
    List<StockOHLCV> weeks =
        stock.completed(
            TimeFrame.WEEKLY, asOf, config.getMonthlySetup().getExpiryWeeks() + SETUP_MONTHS * 5);
    return monthlySetupService.status(setup.get(), weeks, asOf, config.getMonthlySetup())
        == SetupStatus.ACTIVE;
  }

  /** Zones from all four timeframes, overlapping ones merged in favour of the higher timeframe. */
  public List<PriceZone> zones(PointInTimeSeries stock, LocalDate asOf, EngineConfig config) {
    List<PriceZone> zones = new ArrayList<>();
    for (TimeFrame timeFrame : ZONE_TIMEFRAMES) {
      zones.addAll(
          supportResistanceService.findZones(
              stock.completed(timeFrame, asOf, config.getZones().lookback(timeFrame)),
              timeFrame,
              config.getZones()));
    }
    return SupportResistanceService.mergeAcrossTimeframes(
        zones, config.getZones().getMergeTolerancePct());
  }

  private IndicatorSeries indicators(
      PointInTimeSeries series, TimeFrame timeFrame, EngineConfig config) {
    return indicatorSnapshotService.forSeries(series, timeFrame, config.getIndicators());
  }

  private static IndicatorValues valueAt(
      IndicatorSeries series, List<StockOHLCV> candles, int index) {
    return index < candles.size() ? series.at(candles.get(index).getDate()) : null;
  }
}
