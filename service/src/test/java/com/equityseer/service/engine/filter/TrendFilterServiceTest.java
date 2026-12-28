package com.equityseer.service.engine.filter;

import static com.equityseer.service.engine.EngineTestData.dateOnly;
import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.config.engine.TrendFilterConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.IndicatorValues;
import com.equityseer.modal.engine.TrendAssessment;
import com.equityseer.service.engine.indicator.IndicatorSeries;
import com.equityseer.type.engine.TrendDirection;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class TrendFilterServiceTest {

  private static final LocalDate PREVIOUS = LocalDate.of(2024, 1, 1);
  private static final LocalDate CURRENT = LocalDate.of(2025, 1, 1);
  private static final List<StockOHLCV> CANDLES = List.of(dateOnly(CURRENT), dateOnly(PREVIOUS));

  private final TrendFilterService service = new TrendFilterService();
  private final TrendFilterConfig config = TrendFilterConfig.defaults();

  @Test
  void yearlyBullishWithEma20() {
    TrendAssessment result =
        service.yearly(CANDLES, series(values(120, 110, 105.0, 100.0, null), 108), config);

    assertThat(result.direction()).isEqualTo(TrendDirection.BULLISH);
    assertThat(result.slowEmaPeriod()).isEqualTo(20);
    assertThat(result.permitsLong(false)).isTrue();
  }

  @Test
  void yearlyBearishMirrors() {
    TrendAssessment result =
        service.yearly(CANDLES, series(values(80, 90, 95.0, 100.0, null), 92), config);

    assertThat(result.direction()).isEqualTo(TrendDirection.BEARISH);
    assertThat(result.permitsLong(true)).isFalse();
  }

  @Test
  void yearlyFlatOrFallingEma5IsSideways() {
    TrendAssessment result =
        service.yearly(CANDLES, series(values(120, 110, 105.0, 100.0, null), 111), config);

    assertThat(result.direction()).isEqualTo(TrendDirection.SIDEWAYS);
  }

  @Test
  void yearlyFallsBackToEma10WithoutEma20() {
    TrendAssessment result =
        service.yearly(CANDLES, series(values(120, 110, 105.0, null, null), 108), config);

    assertThat(result.sufficientData()).isTrue();
    assertThat(result.slowEmaPeriod()).isEqualTo(10);
    assertThat(result.direction()).isEqualTo(TrendDirection.BULLISH);
  }

  @Test
  void yearlyWithoutFallbackIsInsufficient() {
    TrendFilterConfig noFallback = config.toBuilder().yearlyFallbackToShortEma(false).build();

    TrendAssessment result =
        service.yearly(CANDLES, series(values(120, 110, 105.0, null, null), 108), noFallback);

    assertThat(result.sufficientData()).isFalse();
    assertThat(result.permitsLong(true)).isTrue();
    assertThat(result.permitsLong(false)).isFalse();
  }

  @Test
  void yearlyWithTooFewCandlesIsInsufficient() {
    TrendAssessment result =
        service.yearly(List.of(dateOnly(CURRENT)), IndicatorSeries.empty(), config);

    assertThat(result.sufficientData()).isFalse();
    assertThat(result.reasons()).isNotEmpty();
  }

  @Test
  void quarterlyBullishNeedsAdxAboveThreshold() {
    TrendAssessment strong =
        service.quarterly(CANDLES, series(values(120, 110, 105.0, 100.0, 25.0), 108), config);
    TrendAssessment weak =
        service.quarterly(CANDLES, series(values(120, 110, 105.0, 100.0, 15.0), 108), config);

    assertThat(strong.direction()).isEqualTo(TrendDirection.BULLISH);
    assertThat(weak.direction()).isEqualTo(TrendDirection.SIDEWAYS);
    assertThat(weak.adxPassed()).isFalse();
  }

  @Test
  void quarterlyAdxCanBeDisabled() {
    TrendFilterConfig noAdx = config.toBuilder().quarterlyAdxFilterEnabled(false).build();

    TrendAssessment result =
        service.quarterly(CANDLES, series(values(120, 110, 105.0, 100.0, 15.0), 108), noAdx);

    assertThat(result.direction()).isEqualTo(TrendDirection.BULLISH);
  }

  @Test
  void quarterlyMissingAdxFollowsInsufficientHistoryPolicy() {
    TrendFilterConfig strict = config.toBuilder().allowInsufficientHistory(false).build();

    assertThat(
            service
                .quarterly(CANDLES, series(values(120, 110, 105.0, 100.0, null), 108), config)
                .direction())
        .isEqualTo(TrendDirection.BULLISH);
    assertThat(
            service
                .quarterly(CANDLES, series(values(120, 110, 105.0, 100.0, null), 108), strict)
                .direction())
        .isEqualTo(TrendDirection.SIDEWAYS);
  }

  @Test
  void quarterlyWithoutEma20IsInsufficient() {
    TrendAssessment result =
        service.quarterly(CANDLES, series(values(120, 110, 105.0, null, 30.0), 108), config);

    assertThat(result.sufficientData()).isFalse();
  }

  private static IndicatorValues values(
      double close, double emaFast, Double emaShort, Double emaMedium, Double adx) {
    return indicator(CURRENT, close, emaFast, emaShort, emaMedium, adx);
  }

  private static IndicatorSeries series(IndicatorValues current, double previousEmaFast) {
    return IndicatorSeries.of(
        List.of(current, indicator(PREVIOUS, 100, previousEmaFast, null, null, null)));
  }

  private static IndicatorValues indicator(
      LocalDate date, double close, double emaFast, Double emaShort, Double emaMedium, Double adx) {
    return new IndicatorValues(
        date, close, close, close, close, 1, emaFast, emaShort, emaMedium, null, null, adx, null,
        null, null, null);
  }
}
