package com.equityseer.util;

import static com.equityseer.service.engine.EngineTestData.candle;
import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.type.TimeFrame;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class CandleAggregatorTest {

  private static final List<StockOHLCV> DAILY =
      List.of(
          candle(LocalDate.of(2026, 3, 30), 100, 105, 99, 104, 10),
          candle(LocalDate.of(2026, 3, 31), 104, 110, 103, 108, 20),
          candle(LocalDate.of(2026, 4, 1), 108, 109, 95, 97, 30),
          candle(LocalDate.of(2026, 4, 2), 97, 101, 96, 100, 40));

  @Test
  void weekly_combinesOpenFirstCloseLastHighMaxLowMinVolumeSum() {
    List<StockOHLCV> weekly = CandleAggregator.aggregate(DAILY, TimeFrame.WEEKLY);

    assertThat(weekly).hasSize(1);
    StockOHLCV week = weekly.get(0);
    assertThat(week.getDate()).isEqualTo(LocalDate.of(2026, 3, 30));
    assertThat(week.getOpen()).isEqualByComparingTo(BigDecimal.valueOf(100));
    assertThat(week.getHigh()).isEqualByComparingTo(BigDecimal.valueOf(110));
    assertThat(week.getLow()).isEqualByComparingTo(BigDecimal.valueOf(95));
    assertThat(week.getClose()).isEqualByComparingTo(BigDecimal.valueOf(100));
    assertThat(week.getVolume()).isEqualTo(100L);
  }

  @Test
  void monthly_splitsAtMonthBoundaryNewestFirst() {
    List<StockOHLCV> monthly = CandleAggregator.aggregate(DAILY, TimeFrame.MONTHLY);

    assertThat(monthly)
        .extracting(StockOHLCV::getDate)
        .containsExactly(LocalDate.of(2026, 4, 1), LocalDate.of(2026, 3, 1));
    assertThat(monthly.get(1).getClose()).isEqualByComparingTo(BigDecimal.valueOf(108));
    assertThat(monthly.get(0).getOpen()).isEqualByComparingTo(BigDecimal.valueOf(108));
  }

  @Test
  void quarterlyAndYearly_useQuarterAndYearStarts() {
    assertThat(CandleAggregator.aggregate(DAILY, TimeFrame.QUARTERLY))
        .extracting(StockOHLCV::getDate)
        .containsExactly(LocalDate.of(2026, 4, 1), LocalDate.of(2026, 1, 1));
    assertThat(CandleAggregator.aggregate(DAILY, TimeFrame.YEARLY))
        .extracting(StockOHLCV::getDate)
        .containsExactly(LocalDate.of(2026, 1, 1));
  }

  @Test
  void periodStartAndEnd() {
    LocalDate wednesday = LocalDate.of(2026, 8, 19);

    assertThat(CandleAggregator.periodStart(wednesday, TimeFrame.WEEKLY))
        .isEqualTo(LocalDate.of(2026, 8, 17));
    assertThat(CandleAggregator.periodEnd(LocalDate.of(2026, 8, 17), TimeFrame.WEEKLY))
        .isEqualTo(LocalDate.of(2026, 8, 23));
    assertThat(CandleAggregator.periodEnd(LocalDate.of(2028, 2, 1), TimeFrame.MONTHLY))
        .isEqualTo(LocalDate.of(2028, 2, 29));
    assertThat(CandleAggregator.quarterStart(wednesday)).isEqualTo(LocalDate.of(2026, 7, 1));
    assertThat(CandleAggregator.periodEnd(LocalDate.of(2026, 7, 1), TimeFrame.QUARTERLY))
        .isEqualTo(LocalDate.of(2026, 9, 30));
    assertThat(CandleAggregator.periodEnd(LocalDate.of(2026, 1, 1), TimeFrame.YEARLY))
        .isEqualTo(LocalDate.of(2026, 12, 31));
    assertThat(CandleAggregator.periodEnd(wednesday, TimeFrame.DAILY)).isEqualTo(wednesday);
  }

  @Test
  void daily_returnsInput() {
    assertThat(CandleAggregator.aggregate(DAILY, TimeFrame.DAILY)).isSameAs(DAILY);
  }
}
