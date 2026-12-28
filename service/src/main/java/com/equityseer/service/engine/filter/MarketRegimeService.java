package com.equityseer.service.engine.filter;

import com.equityseer.config.engine.EngineConfig;
import com.equityseer.config.engine.RegimeConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.IndicatorValues;
import com.equityseer.modal.engine.RegimeAssessment;
import com.equityseer.modal.engine.TrendAssessment;
import com.equityseer.service.engine.indicator.IndicatorSeries;
import com.equityseer.service.engine.indicator.IndicatorSnapshotService;
import com.equityseer.service.engine.series.PointInTimeSeries;
import com.equityseer.type.TimeFrame;
import com.equityseer.type.engine.MarketRegime;
import com.equityseer.type.engine.TrendDirection;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Broad-market regime from the benchmark's completed yearly, quarterly and monthly candles.
 *
 * <p>Each timeframe scores +1 bullish, -1 bearish or 0. A score of +3 with quarterly ADX above the
 * strong threshold and monthly EMA5/EMA20 separation of at least the configured minimum is
 * STRONG_BULLISH; +2 or +3 otherwise is WEAK_BULLISH; bearish scores mirror this; anything else is
 * SIDEWAYS. The regime caps how much of the portfolio may be invested.
 */
@Service
@RequiredArgsConstructor
public class MarketRegimeService {

  private final IndicatorSnapshotService indicatorSnapshotService;
  private final TrendFilterService trendFilterService;

  public RegimeAssessment assess(PointInTimeSeries benchmark, LocalDate asOf, EngineConfig config) {
    TrendAssessment yearly =
        trendFilterService.yearly(
            benchmark.completed(TimeFrame.YEARLY, asOf),
            indicators(benchmark, TimeFrame.YEARLY, config),
            config.getTrend());
    TrendAssessment quarterly =
        trendFilterService.quarterly(
            benchmark.completed(TimeFrame.QUARTERLY, asOf),
            indicators(benchmark, TimeFrame.QUARTERLY, config),
            config.getTrend());
    List<StockOHLCV> months = benchmark.completed(TimeFrame.MONTHLY, asOf, 1);
    IndicatorValues month =
        months.isEmpty()
            ? null
            : indicators(benchmark, TimeFrame.MONTHLY, config).at(months.get(0).getDate());
    return classify(benchmark.symbol(), asOf, yearly, quarterly, month, config);
  }

  RegimeAssessment classify(
      String benchmarkSymbol,
      LocalDate asOf,
      TrendAssessment yearly,
      TrendAssessment quarterly,
      IndicatorValues month,
      EngineConfig config) {
    TrendDirection monthly = monthlyDirection(month);
    double separation =
        month == null || month.emaFast() == null || month.emaMedium() == null
            ? 0.0
            : MonthlySetupService.emaSeparationPct(
                month.emaFast(), month.emaMedium(), month.close());
    int score = score(yearly.direction()) + score(quarterly.direction()) + score(monthly);
    RegimeConfig regimeConfig = config.getRegime();
    boolean strong =
        quarterly.adx() != null
            && quarterly.adx() > config.getIndicators().getAdxStrongThreshold()
            && separation >= regimeConfig.getStrongMinEmaSeparationPct();
    MarketRegime regime = regime(score, strong);
    List<String> reasons = new ArrayList<>();
    reasons.add(
        "yearly " + yearly.direction() + (yearly.sufficientData() ? "" : " (insufficient)"));
    reasons.add(
        "quarterly "
            + quarterly.direction()
            + (quarterly.sufficientData() ? "" : " (insufficient)"));
    reasons.add("monthly " + monthly);
    reasons.add(String.format("alignment %d, strong trend %s", score, strong));
    return new RegimeAssessment(
        benchmarkSymbol,
        asOf,
        regime,
        regimeConfig.maxAllocation(regime),
        yearly.direction(),
        quarterly.direction(),
        monthly,
        score,
        quarterly.adx(),
        separation,
        reasons);
  }

  static MarketRegime regime(int score, boolean strongTrend) {
    if (score >= 3 && strongTrend) {
      return MarketRegime.STRONG_BULLISH;
    }
    if (score >= 2) {
      return MarketRegime.WEAK_BULLISH;
    }
    if (score <= -3 && strongTrend) {
      return MarketRegime.STRONG_BEARISH;
    }
    if (score <= -2) {
      return MarketRegime.WEAK_BEARISH;
    }
    return MarketRegime.SIDEWAYS;
  }

  /** Close and EMA5 both above EMA20 is bullish, both below is bearish. */
  static TrendDirection monthlyDirection(IndicatorValues month) {
    if (month == null || month.emaFast() == null || month.emaMedium() == null) {
      return TrendDirection.SIDEWAYS;
    }
    if (month.close() > month.emaFast() && month.emaFast() > month.emaMedium()) {
      return TrendDirection.BULLISH;
    }
    if (month.close() < month.emaFast() && month.emaFast() < month.emaMedium()) {
      return TrendDirection.BEARISH;
    }
    return TrendDirection.SIDEWAYS;
  }

  private static int score(TrendDirection direction) {
    return switch (direction) {
      case BULLISH -> 1;
      case BEARISH -> -1;
      case SIDEWAYS -> 0;
    };
  }

  private IndicatorSeries indicators(
      PointInTimeSeries series, TimeFrame timeFrame, EngineConfig config) {
    return indicatorSnapshotService.forSeries(series, timeFrame, config.getIndicators());
  }
}
