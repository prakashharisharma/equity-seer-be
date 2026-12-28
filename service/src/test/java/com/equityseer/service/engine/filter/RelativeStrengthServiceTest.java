package com.equityseer.service.engine.filter;

import static com.equityseer.service.engine.EngineTestData.dailyTrend;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.equityseer.modal.engine.RelativeStrength;
import com.equityseer.service.engine.series.PointInTimeSeries;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class RelativeStrengthServiceTest {

  private static final LocalDate FROM = LocalDate.of(2026, 1, 5);
  private static final LocalDate TO = LocalDate.of(2026, 12, 25);
  private static final LocalDate AS_OF = LocalDate.of(2026, 12, 27);

  private final RelativeStrengthService service = new RelativeStrengthService();
  private final PointInTimeSeries benchmark =
      PointInTimeSeries.of("NIFTYBEES", dailyTrend(FROM, TO, 100, 0.0005, 1000));

  @Test
  void fasterRiserOutperforms() {
    PointInTimeSeries stock = PointInTimeSeries.of("FAST", dailyTrend(FROM, TO, 100, 0.002, 1000));

    RelativeStrength result = service.calculate(stock, benchmark, AS_OF, 26);

    assertThat(result.sufficientData()).isTrue();
    assertThat(result.outperforming()).isTrue();
    assertThat(result.stockReturnPct()).isGreaterThan(result.benchmarkReturnPct());
    assertThat(result.ratio())
        .isCloseTo(
            (1 + result.stockReturnPct() / 100) / (1 + result.benchmarkReturnPct() / 100),
            within(1e-12));
  }

  @Test
  void slowerStockUnderperforms() {
    PointInTimeSeries stock = PointInTimeSeries.of("SLOW", dailyTrend(FROM, TO, 100, -0.001, 1000));

    assertThat(service.calculate(stock, benchmark, AS_OF, 26).outperforming()).isFalse();
  }

  @Test
  void shortHistoryIsInsufficient() {
    PointInTimeSeries stock =
        PointInTimeSeries.of("NEW", dailyTrend(LocalDate.of(2026, 10, 5), TO, 100, 0.002, 1000));

    assertThat(service.calculate(stock, benchmark, AS_OF, 26).sufficientData()).isFalse();
  }

  @Test
  void misalignedWeeksAreInsufficient() {
    PointInTimeSeries stale =
        PointInTimeSeries.of("STALE", dailyTrend(FROM, LocalDate.of(2026, 12, 11), 100, 0.002, 1));

    assertThat(service.calculate(stale, benchmark, AS_OF, 26).sufficientData()).isFalse();
  }
}
