package com.equityseer.service.engine.series;

import static com.equityseer.service.engine.EngineTestData.dailyTrend;
import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.type.TimeFrame;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class PointInTimeSeriesTest {

  private final PointInTimeSeries series =
      PointInTimeSeries.of(
          "TEST",
          dailyTrend(LocalDate.of(2026, 11, 2), LocalDate.of(2026, 12, 24), 100, 0.001, 1000));

  @Test
  void weekCompletesOnlyOnItsSunday() {
    assertThat(series.completed(TimeFrame.WEEKLY, LocalDate.of(2026, 12, 18)))
        .first()
        .extracting(StockOHLCV::getDate)
        .isEqualTo(LocalDate.of(2026, 12, 7));
    assertThat(series.completed(TimeFrame.WEEKLY, LocalDate.of(2026, 12, 20)))
        .first()
        .extracting(StockOHLCV::getDate)
        .isEqualTo(LocalDate.of(2026, 12, 14));
  }

  @Test
  void runningMonthIsNeverReturnedAsCompleted() {
    assertThat(series.completed(TimeFrame.MONTHLY, LocalDate.of(2026, 11, 29))).isEmpty();
    assertThat(series.completed(TimeFrame.MONTHLY, LocalDate.of(2026, 12, 24)))
        .extracting(StockOHLCV::getDate)
        .containsExactly(LocalDate.of(2026, 11, 1));
  }

  @Test
  void completedIsNewestFirstAndCapped() {
    assertThat(series.completed(TimeFrame.WEEKLY, LocalDate.of(2026, 12, 20), 2))
        .extracting(StockOHLCV::getDate)
        .containsExactly(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 7));
  }

  @Test
  void allCandlesIncludesRunningPeriod() {
    assertThat(series.allCandlesNewestFirst(TimeFrame.WEEKLY))
        .first()
        .extracting(StockOHLCV::getDate)
        .isEqualTo(LocalDate.of(2026, 12, 21));
  }

  @Test
  void firstSessionAfterSkipsWeekend() {
    assertThat(series.firstSessionAfter(LocalDate.of(2026, 12, 18)))
        .get()
        .extracting(StockOHLCV::getDate)
        .isEqualTo(LocalDate.of(2026, 12, 21));
    assertThat(series.firstSessionAfter(LocalDate.of(2026, 12, 24))).isEmpty();
  }

  @Test
  void sessionOnReturnsOnlyExactTradingDay() {
    assertThat(series.sessionOn(LocalDate.of(2026, 12, 18)))
        .get()
        .extracting(StockOHLCV::getDate)
        .isEqualTo(LocalDate.of(2026, 12, 18));
    assertThat(series.sessionOn(LocalDate.of(2026, 12, 19))).isEmpty();
    assertThat(series.sessionOn(LocalDate.of(2026, 11, 1))).isEmpty();
    assertThat(series.sessionOn(LocalDate.of(2026, 12, 25))).isEmpty();
  }

  @Test
  void cachedComputesOnce() {
    Object first = series.cached("key", Object::new);

    assertThat(series.cached("key", Object::new)).isSameAs(first);
  }
}
