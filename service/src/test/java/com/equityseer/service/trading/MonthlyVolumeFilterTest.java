package com.equityseer.service.trading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.service.technical.TechnicalAnalysisServiceImpl;
import com.equityseer.type.TimeFrame;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class MonthlyVolumeFilterTest {

  private static final String SYMBOL = "TCS";
  private static final LocalDate FEB_START = LocalDate.of(2026, 2, 1);
  private static final LocalDate FEB_END = LocalDate.of(2026, 2, 28);

  private final StockOHLCVService stockOHLCVService = mock(StockOHLCVService.class);
  private final MonthlyVolumeFilter filter =
      new MonthlyVolumeFilter(stockOHLCVService, new TechnicalAnalysisServiceImpl());

  @Test
  void volumeSma10MustBeAboveTenLakh() {
    assertThat(MonthlyVolumeFilter.passed(1_000_001L)).isTrue();
    assertThat(MonthlyVolumeFilter.passed(1_000_000L)).isFalse();
  }

  @Test
  void usesSameMonthWhenAsOfIsMonthEnd() {
    stub(FEB_END, monthlyCandles(FEB_START, 10, 1_500_000L));

    assertThat(filter.volumeSma10(SYMBOL, FEB_END)).isEqualTo(1_500_000L);
    assertThat(filter.passes(SYMBOL, FEB_END)).isTrue();
  }

  @Test
  void usesPreviousMonthWhenAsOfIsMidMonth() {
    LocalDate janEnd = LocalDate.of(2026, 1, 31);
    stub(janEnd, monthlyCandles(LocalDate.of(2026, 1, 1), 10, 900_000L));

    assertThat(filter.volumeSma10(SYMBOL, LocalDate.of(2026, 2, 15))).isEqualTo(900_000L);
    verify(stockOHLCVService).get(eq(SYMBOL), eq(TimeFrame.MONTHLY), anyInt(), eq(janEnd));
    assertThat(filter.passes(SYMBOL, LocalDate.of(2026, 2, 15))).isFalse();
  }

  @Test
  void returnsNullWhenFewerThanTenMonths() {
    stub(FEB_END, monthlyCandles(FEB_START, 9, 5_000_000L));

    assertThat(filter.volumeSma10(SYMBOL, FEB_END)).isNull();
    assertThat(filter.passes(SYMBOL, FEB_END)).isFalse();
  }

  @Test
  void returnsNullWhenLatestCandleIsNotTheCompletedMonth() {
    stub(FEB_END, monthlyCandles(LocalDate.of(2026, 1, 1), 10, 5_000_000L));

    assertThat(filter.volumeSma10(SYMBOL, FEB_END)).isNull();
  }

  private void stub(LocalDate monthEnd, List<StockOHLCV> candles) {
    when(stockOHLCVService.get(eq(SYMBOL), eq(TimeFrame.MONTHLY), anyInt(), eq(monthEnd)))
        .thenReturn(candles);
  }

  private static List<StockOHLCV> monthlyCandles(LocalDate latest, int count, long volume) {
    List<StockOHLCV> candles = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      StockOHLCV candle = new StockOHLCV();
      candle.setSymbol(SYMBOL);
      candle.setDate(latest.minusMonths(i));
      candle.setOpen(BigDecimal.valueOf(100));
      candle.setHigh(BigDecimal.valueOf(110));
      candle.setLow(BigDecimal.valueOf(95));
      candle.setClose(BigDecimal.valueOf(105));
      candle.setVolume(volume);
      candles.add(candle);
    }
    return candles;
  }
}
