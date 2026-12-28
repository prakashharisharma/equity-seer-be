package com.equityseer.service.engine.filter;

import static com.equityseer.service.engine.EngineTestData.candle;
import static com.equityseer.service.engine.EngineTestData.dateOnly;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.equityseer.config.engine.MonthlySetupConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.IndicatorValues;
import com.equityseer.modal.engine.MonthlySetup;
import com.equityseer.service.engine.indicator.IndicatorSeries;
import com.equityseer.type.engine.SetupStatus;
import com.equityseer.type.engine.TrendDirection;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class MonthlySetupServiceTest {

  private static final LocalDate JAN = LocalDate.of(2026, 1, 1);
  private static final LocalDate FEB = LocalDate.of(2026, 2, 1);
  private static final LocalDate MAR = LocalDate.of(2026, 3, 1);
  private static final List<StockOHLCV> MONTHS =
      List.of(dateOnly(MAR), dateOnly(FEB), dateOnly(JAN));

  private final MonthlySetupService service = new MonthlySetupService();
  private final MonthlySetupConfig config = MonthlySetupConfig.defaults();

  @Test
  void bullishSetupWhenEveryConditionHolds() {
    MonthlySetup setup = service.evaluate(MONTHS, bullishSeries(116, 100.0), config);

    assertThat(setup.direction()).isEqualTo(TrendDirection.BULLISH);
    assertThat(setup.monthEnd()).isEqualTo(LocalDate.of(2026, 3, 31));
    assertThat(setup.firstActiveWeekEnd()).isEqualTo(LocalDate.of(2026, 4, 5));
    assertThat(setup.expiryWeekEnd()).isEqualTo(LocalDate.of(2026, 4, 26));
    assertThat(setup.emaSeparationPct()).isGreaterThan(1.0);
  }

  @Test
  void bearishSetupMirrors() {
    IndicatorSeries series =
        IndicatorSeries.of(
            List.of(
                month(JAN, 100, 101, 99, 100, 104, 100),
                month(FEB, 100, 107, 99, 106, 106, 100),
                month(MAR, 110, 111, 94, 95, 103, 110)));

    assertThat(service.evaluate(MONTHS, series, config).direction())
        .isEqualTo(TrendDirection.BEARISH);
  }

  @Test
  void largeUpperWickRejectsSetup() {
    MonthlySetup setup = service.evaluate(MONTHS, bullishSeries(120, 100.0), config);

    assertThat(setup.direction()).isEqualTo(TrendDirection.SIDEWAYS);
  }

  @Test
  void narrowEmaSeparationRejectsSetup() {
    MonthlySetup setup = service.evaluate(MONTHS, bullishSeries(116, 105.5), config);

    assertThat(setup.direction()).isEqualTo(TrendDirection.SIDEWAYS);
  }

  @Test
  void ema5MustTurnUpFromAFall() {
    IndicatorSeries series =
        IndicatorSeries.of(
            List.of(
                month(JAN, 100, 101, 99, 100, 103, 100),
                month(FEB, 106, 107, 99, 100, 104, 100),
                month(MAR, 100, 116, 99, 115, 106, 100)));

    assertThat(service.evaluate(MONTHS, series, config).direction())
        .isEqualTo(TrendDirection.SIDEWAYS);
  }

  @Test
  void statusMovesFromPendingToActiveToExpired() {
    MonthlySetup setup = service.evaluate(MONTHS, bullishSeries(116, 100.0), config);

    assertThat(service.status(setup, List.of(), LocalDate.of(2026, 4, 4), config))
        .isEqualTo(SetupStatus.PENDING);
    assertThat(service.status(setup, List.of(), LocalDate.of(2026, 4, 5), config))
        .isEqualTo(SetupStatus.ACTIVE);
    assertThat(service.status(setup, List.of(), LocalDate.of(2026, 4, 26), config))
        .isEqualTo(SetupStatus.ACTIVE);
    assertThat(service.status(setup, List.of(), LocalDate.of(2026, 5, 3), config))
        .isEqualTo(SetupStatus.EXPIRED);
  }

  @Test
  void weeklyCloseBelowSetupLowInvalidates() {
    MonthlySetup setup = service.evaluate(MONTHS, bullishSeries(116, 100.0), config);
    List<StockOHLCV> weeks =
        List.of(
            candle(LocalDate.of(2026, 4, 6), 110, 111, 97, 98, 1),
            candle(LocalDate.of(2026, 3, 30), 115, 117, 112, 114, 1));

    assertThat(service.status(setup, weeks, LocalDate.of(2026, 4, 5), config))
        .isEqualTo(SetupStatus.ACTIVE);
    assertThat(service.status(setup, weeks, LocalDate.of(2026, 4, 12), config))
        .isEqualTo(SetupStatus.INVALIDATED);
  }

  @Test
  void latestBullishSetupRespectsExpiry() {
    IndicatorSeries series = bullishSeries(116, 100.0);

    assertThat(service.latestBullishSetup(MONTHS, series, config, LocalDate.of(2026, 4, 12)))
        .isPresent();
    assertThat(service.latestBullishSetup(MONTHS, series, config, LocalDate.of(2026, 5, 3)))
        .isEmpty();
  }

  @Test
  void helpers() {
    assertThat(MonthlySetupService.emaSeparationPct(106, 100, 120)).isCloseTo(5.0, within(1e-9));
    assertThat(MonthlySetupService.slopeTurnsUp(105, 104, 106)).isTrue();
    assertThat(MonthlySetupService.slopeTurnsUp(103, 104, 106)).isFalse();
    assertThat(MonthlySetupService.slopeTurnsDown(103, 104, 102)).isTrue();
    assertThat(MonthlySetupService.strongCandle(100, 116, 99, 115, 0.2, true)).isTrue();
    assertThat(MonthlySetupService.strongCandle(100, 100, 100, 100, 0.2, true)).isFalse();
  }

  /** Jan EMA5 105, Feb red with EMA5 104, Mar green 100 -> 115 with EMA5 106. */
  private static IndicatorSeries bullishSeries(double marchHigh, double marchEma20) {
    return IndicatorSeries.of(
        List.of(
            month(JAN, 100, 101, 99, 100, 105, 100),
            month(FEB, 106, 107, 99, 100, 104, 100),
            month(MAR, 100, marchHigh, 99, 115, 106, marchEma20)));
  }

  private static IndicatorValues month(
      LocalDate date,
      double open,
      double high,
      double low,
      double close,
      double emaFast,
      double emaMedium) {
    return new IndicatorValues(
        date, open, high, low, close, 1, emaFast, null, emaMedium, null, null, null, null, null,
        null, null);
  }
}
