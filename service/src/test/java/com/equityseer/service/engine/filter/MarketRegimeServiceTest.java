package com.equityseer.service.engine.filter;

import static com.equityseer.service.engine.EngineTestData.dailyTrend;
import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.config.engine.EngineConfig;
import com.equityseer.modal.engine.IndicatorValues;
import com.equityseer.modal.engine.RegimeAssessment;
import com.equityseer.modal.engine.TrendAssessment;
import com.equityseer.service.engine.indicator.IndicatorSnapshotService;
import com.equityseer.service.engine.indicator.VolumeAnalysisService;
import com.equityseer.service.engine.series.PointInTimeSeries;
import com.equityseer.service.technical.TechnicalAnalysisServiceImpl;
import com.equityseer.type.TimeFrame;
import com.equityseer.type.engine.MarketRegime;
import com.equityseer.type.engine.TrendDirection;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class MarketRegimeServiceTest {

  private static final LocalDate AS_OF = LocalDate.of(2026, 12, 27);

  private final MarketRegimeService service =
      new MarketRegimeService(
          new IndicatorSnapshotService(
              new TechnicalAnalysisServiceImpl(), new VolumeAnalysisService()),
          new TrendFilterService());
  private final EngineConfig config = EngineConfig.defaults();

  @Test
  void regimeFromAlignmentScoreAndTrendStrength() {
    assertThat(MarketRegimeService.regime(3, true)).isEqualTo(MarketRegime.STRONG_BULLISH);
    assertThat(MarketRegimeService.regime(3, false)).isEqualTo(MarketRegime.WEAK_BULLISH);
    assertThat(MarketRegimeService.regime(2, true)).isEqualTo(MarketRegime.WEAK_BULLISH);
    assertThat(MarketRegimeService.regime(1, true)).isEqualTo(MarketRegime.SIDEWAYS);
    assertThat(MarketRegimeService.regime(-1, true)).isEqualTo(MarketRegime.SIDEWAYS);
    assertThat(MarketRegimeService.regime(-2, true)).isEqualTo(MarketRegime.WEAK_BEARISH);
    assertThat(MarketRegimeService.regime(-3, true)).isEqualTo(MarketRegime.STRONG_BEARISH);
  }

  @Test
  void monthlyDirectionNeedsCloseAndEma5OnTheSameSideOfEma20() {
    assertThat(MarketRegimeService.monthlyDirection(month(110, 105, 100)))
        .isEqualTo(TrendDirection.BULLISH);
    assertThat(MarketRegimeService.monthlyDirection(month(90, 95, 100)))
        .isEqualTo(TrendDirection.BEARISH);
    assertThat(MarketRegimeService.monthlyDirection(month(104, 105, 100)))
        .isEqualTo(TrendDirection.SIDEWAYS);
    assertThat(MarketRegimeService.monthlyDirection(null)).isEqualTo(TrendDirection.SIDEWAYS);
  }

  @Test
  void classifyMapsRegimeToMaximumAllocation() {
    RegimeAssessment strong =
        service.classify(
            "NIFTYBEES",
            AS_OF,
            trend(TrendDirection.BULLISH, 30.0),
            trend(TrendDirection.BULLISH, 30.0),
            month(110, 105, 100),
            config);
    RegimeAssessment sideways =
        service.classify(
            "NIFTYBEES",
            AS_OF,
            trend(TrendDirection.BULLISH, 30.0),
            trend(TrendDirection.BEARISH, 30.0),
            month(104, 105, 100),
            config);

    assertThat(strong.regime()).isEqualTo(MarketRegime.STRONG_BULLISH);
    assertThat(strong.maxInvestedAllocation()).isEqualByComparingTo(BigDecimal.ONE);
    assertThat(sideways.regime()).isEqualTo(MarketRegime.SIDEWAYS);
    assertThat(sideways.maxInvestedAllocation()).isEqualByComparingTo(new BigDecimal("0.40"));
  }

  @Test
  void weakQuarterlyAdxDowngradesFullAlignmentToWeakBullish() {
    RegimeAssessment result =
        service.classify(
            "NIFTYBEES",
            AS_OF,
            trend(TrendDirection.BULLISH, 30.0),
            trend(TrendDirection.BULLISH, 22.0),
            month(110, 105, 100),
            config);

    assertThat(result.regime()).isEqualTo(MarketRegime.WEAK_BULLISH);
    assertThat(result.maxInvestedAllocation()).isEqualByComparingTo(new BigDecimal("0.75"));
  }

  @Test
  void steadyLongUptrendIsStrongBullishAndDowntrendStrongBearish() {
    PointInTimeSeries up =
        PointInTimeSeries.of(
            "UP", dailyTrend(LocalDate.of(1996, 1, 1), AS_OF, 100, 0.0005, 1_000_000));
    PointInTimeSeries down =
        PointInTimeSeries.of(
            "DOWN", dailyTrend(LocalDate.of(1996, 1, 1), AS_OF, 10_000, -0.0003, 1_000_000));

    assertThat(service.assess(up, AS_OF, config).regime()).isEqualTo(MarketRegime.STRONG_BULLISH);
    assertThat(service.assess(down, AS_OF, config).regime()).isEqualTo(MarketRegime.STRONG_BEARISH);
  }

  @Test
  void shortHistoryCannotBeBullishOnAllThreeTimeframes() {
    PointInTimeSeries young =
        PointInTimeSeries.of(
            "YOUNG", dailyTrend(LocalDate.of(2024, 1, 1), AS_OF, 100, 0.0005, 1_000_000));

    RegimeAssessment result = service.assess(young, AS_OF, config);

    assertThat(result.yearly()).isEqualTo(TrendDirection.SIDEWAYS);
    assertThat(result.regime()).isNotEqualTo(MarketRegime.STRONG_BULLISH);
  }

  private static TrendAssessment trend(TrendDirection direction, Double adx) {
    return new TrendAssessment(
        TimeFrame.QUARTERLY,
        AS_OF,
        true,
        direction,
        true,
        100,
        100.0,
        99.0,
        null,
        95.0,
        null,
        adx,
        20,
        List.of());
  }

  private static IndicatorValues month(double close, double emaFast, double emaMedium) {
    return new IndicatorValues(
        AS_OF, close, close, close, close, 1, emaFast, null, emaMedium, null, null, null, null,
        null, null, null);
  }
}
