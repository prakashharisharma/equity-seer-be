package com.equityseer.service.engine.filter;

import static com.equityseer.service.engine.EngineTestData.candle;
import static com.equityseer.service.engine.EngineTestData.dailyTrend;
import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.config.engine.UniverseConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.UniverseCheck;
import com.equityseer.service.engine.series.PointInTimeSeries;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class UniverseFilterServiceTest {

  private static final LocalDate FROM = LocalDate.of(2024, 1, 1);
  private static final LocalDate TO = LocalDate.of(2026, 12, 25);
  private static final LocalDate AS_OF = LocalDate.of(2026, 12, 27);

  private final UniverseFilterService service = new UniverseFilterService();
  private final UniverseConfig config = UniverseConfig.defaults();

  @Test
  void liquidPricedSeasonedStockIsEligible() {
    UniverseCheck check =
        service.check(
            PointInTimeSeries.of("OK", dailyTrend(FROM, TO, 100, 0.0, 1_000_000)), AS_OF, config);

    assertThat(check.eligible()).isTrue();
    assertThat(check.reasons()).isEmpty();
    assertThat(check.historyWeeks()).isGreaterThanOrEqualTo(104);
  }

  @Test
  void illiquidCheapYoungStockFailsEachCheck() {
    UniverseCheck check =
        service.check(
            PointInTimeSeries.of("BAD", dailyTrend(LocalDate.of(2026, 6, 1), TO, 10, 0.0, 1_000)),
            AS_OF,
            config);

    assertThat(check.eligible()).isFalse();
    assertThat(check.reasons()).hasSize(4);
  }

  @Test
  void staleDataIsFlagged() {
    UniverseCheck check =
        service.check(
            PointInTimeSeries.of(
                "SUSP", dailyTrend(FROM, LocalDate.of(2026, 12, 4), 100, 0.0, 1_000_000)),
            AS_OF,
            config);

    assertThat(check.eligible()).isFalse();
    assertThat(check.reasons()).anyMatch(reason -> reason.contains("no trade"));
  }

  @Test
  void suspectedSplitInsideWindowExcludesStock() {
    List<StockOHLCV> daily = new ArrayList<>(dailyTrend(FROM, TO, 100, 0.0, 1_000_000));
    int splitIndex = daily.size() - 100;
    for (int i = splitIndex; i < daily.size(); i++) {
      StockOHLCV c = daily.get(i);
      daily.set(i, candle(c.getDate(), 50, 50.5, 49.5, 50, 2_000_000));
    }

    UniverseCheck check = service.check(PointInTimeSeries.of("SPLIT", daily), AS_OF, config);

    assertThat(check.eligible()).isFalse();
    assertThat(check.suspectedCorporateActionDate()).isEqualTo(daily.get(splitIndex).getDate());
  }

  @Test
  void spreadFilterCannotPassWithoutQuoteData() {
    UniverseConfig withSpread = config.toBuilder().spreadFilterEnabled(true).build();

    UniverseCheck check =
        service.check(
            PointInTimeSeries.of("OK", dailyTrend(FROM, TO, 100, 0.0, 1_000_000)),
            AS_OF,
            withSpread);

    assertThat(check.eligible()).isFalse();
  }
}
