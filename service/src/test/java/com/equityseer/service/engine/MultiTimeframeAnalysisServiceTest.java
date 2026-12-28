package com.equityseer.service.engine;

import static com.equityseer.service.engine.EngineTestData.dailyTrend;
import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.config.engine.EngineConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.MultiTimeframeSnapshot;
import com.equityseer.modal.engine.PriceZone;
import com.equityseer.service.engine.filter.MonthlySetupService;
import com.equityseer.service.engine.filter.RelativeStrengthService;
import com.equityseer.service.engine.filter.TrendFilterService;
import com.equityseer.service.engine.filter.UniverseFilterService;
import com.equityseer.service.engine.indicator.IndicatorSnapshotService;
import com.equityseer.service.engine.indicator.VolumeAnalysisService;
import com.equityseer.service.engine.series.PointInTimeSeries;
import com.equityseer.service.engine.zone.SupportResistanceService;
import com.equityseer.service.technical.TechnicalAnalysisServiceImpl;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class MultiTimeframeAnalysisServiceTest {

  private static final LocalDate AS_OF = LocalDate.of(2025, 6, 29);

  private final MultiTimeframeAnalysisService service =
      new MultiTimeframeAnalysisService(
          null,
          new IndicatorSnapshotService(
              new TechnicalAnalysisServiceImpl(), new VolumeAnalysisService()),
          new SupportResistanceService(),
          new TrendFilterService(),
          new MonthlySetupService(),
          new RelativeStrengthService(),
          new UniverseFilterService());
  private final EngineConfig config = EngineConfig.defaults();

  @Test
  void laterHistoryDoesNotChangeTheSnapshot() {
    List<StockOHLCV> full = wave(LocalDate.of(2026, 12, 25));
    List<StockOHLCV> truncated = new ArrayList<>();
    for (StockOHLCV candle : full) {
      if (!candle.getDate().isAfter(AS_OF)) {
        truncated.add(candle);
      }
    }
    PointInTimeSeries benchmark =
        PointInTimeSeries.of(
            "NIFTYBEES",
            dailyTrend(LocalDate.of(2010, 1, 4), LocalDate.of(2026, 12, 25), 100, 0.0003, 1));

    MultiTimeframeSnapshot withFuture =
        service.analyze(PointInTimeSeries.of("WAVE", full), benchmark, AS_OF, config);
    MultiTimeframeSnapshot withoutFuture =
        service.analyze(PointInTimeSeries.of("WAVE", truncated), benchmark, AS_OF, config);

    assertThat(withFuture).isEqualTo(withoutFuture);
    assertThat(withFuture.weekly().date()).isEqualTo(LocalDate.of(2025, 6, 23));
    assertThat(withFuture.relativeStrength().sufficientData()).isTrue();
    assertThat(withFuture.universe().eligible()).isTrue();
  }

  @Test
  void zonesComeFromSeveralTimeframes() {
    PointInTimeSeries series = PointInTimeSeries.of("WAVE", wave(AS_OF));

    List<PriceZone> zones = service.zones(series, AS_OF, config);

    assertThat(zones).isNotEmpty();
    assertThat(zones).allMatch(zone -> zone.zoneLow() <= zone.zoneHigh());
  }

  /** Oscillating prices (about 26-week cycle) so swing highs and lows repeat at similar levels. */
  private static List<StockOHLCV> wave(LocalDate to) {
    List<StockOHLCV> candles = new ArrayList<>();
    List<StockOHLCV> base = dailyTrend(LocalDate.of(2010, 1, 4), to, 100, 0.0, 1_000_000);
    for (int i = 0; i < base.size(); i++) {
      double close = 200 + 40 * Math.sin(2 * Math.PI * i / 130.0);
      double open = 200 + 40 * Math.sin(2 * Math.PI * (i - 1) / 130.0);
      candles.add(
          EngineTestData.candle(
              base.get(i).getDate(),
              open,
              Math.max(open, close) * 1.005,
              Math.min(open, close) * 0.995,
              close,
              1_000_000));
    }
    return candles;
  }
}
