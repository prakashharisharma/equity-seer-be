package com.equityseer.service.engine.indicator;

import static com.equityseer.service.engine.EngineTestData.dailyTrend;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.equityseer.config.engine.IndicatorConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.IndicatorValues;
import com.equityseer.service.engine.series.PointInTimeSeries;
import com.equityseer.service.technical.TechnicalAnalysisServiceImpl;
import com.equityseer.type.TimeFrame;
import com.equityseer.type.engine.TrendStrength;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class IndicatorSnapshotServiceTest {

  private final IndicatorSnapshotService service =
      new IndicatorSnapshotService(new TechnicalAnalysisServiceImpl(), new VolumeAnalysisService());

  @Test
  void weeklyEma5MatchesSmaSeededEmaOfWeeklyCloses() {
    PointInTimeSeries series =
        PointInTimeSeries.of(
            "TEST",
            dailyTrend(LocalDate.of(2026, 1, 5), LocalDate.of(2026, 6, 26), 100, 0.002, 1000));
    IndicatorSeries indicators =
        service.forSeries(series, TimeFrame.WEEKLY, IndicatorConfig.defaults());
    List<StockOHLCV> weeks = series.completed(TimeFrame.WEEKLY, LocalDate.of(2026, 6, 28));

    double ema = 0;
    for (int i = weeks.size() - 1; i >= weeks.size() - 5; i--) {
      ema += weeks.get(i).getClose().doubleValue() / 5.0;
    }
    for (int i = weeks.size() - 6; i >= 0; i--) {
      ema = (weeks.get(i).getClose().doubleValue() - ema) * (2.0 / 6.0) + ema;
    }

    IndicatorValues latest = indicators.at(weeks.get(0).getDate());
    assertThat(latest.emaFast()).isCloseTo(ema, within(1e-9));
    assertThat(indicators.at(weeks.get(weeks.size() - 4).getDate()).emaFast()).isNull();
    assertThat(latest.emaTrend()).isNull();
  }

  @Test
  void forSeriesIsCachedPerConfiguration() {
    PointInTimeSeries series =
        PointInTimeSeries.of(
            "TEST",
            dailyTrend(LocalDate.of(2026, 1, 5), LocalDate.of(2026, 3, 27), 100, 0.002, 1000));

    IndicatorSeries first = service.forSeries(series, TimeFrame.WEEKLY, IndicatorConfig.defaults());

    assertThat(service.forSeries(series, TimeFrame.WEEKLY, IndicatorConfig.defaults()))
        .isSameAs(first);
  }

  @Test
  void trendStrengthBands() {
    IndicatorConfig config = IndicatorConfig.defaults();

    assertThat(IndicatorSnapshotService.trendStrength(30.0, config))
        .isEqualTo(TrendStrength.STRONG);
    assertThat(IndicatorSnapshotService.trendStrength(22.0, config))
        .isEqualTo(TrendStrength.DEVELOPING);
    assertThat(IndicatorSnapshotService.trendStrength(19.0, config))
        .isEqualTo(TrendStrength.NEUTRAL);
    assertThat(IndicatorSnapshotService.trendStrength(10.0, config)).isEqualTo(TrendStrength.WEAK);
    assertThat(IndicatorSnapshotService.trendStrength(null, config))
        .isEqualTo(TrendStrength.UNKNOWN);
  }
}
