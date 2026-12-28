package com.equityseer.service.trading;

import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.service.technical.TechnicalAnalysisServiceImpl;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class MonthlyTurnoverFilterTest {

  private static final String SYMBOL = "TCS";
  private static final LocalDate SIGNAL_DATE = LocalDate.of(2026, 1, 31);
  private static final long TEN_CRORE = 100_000_000L;
  private static final double MONTHLY_CLOSE = 200.0;
  private static final long SMA10_AT_TEN_CRORE_TURNOVER = TEN_CRORE / 200L;

  private final MonthlyTurnoverFilter filter =
      new MonthlyTurnoverFilter(new TechnicalAnalysisServiceImpl());

  @Test
  void rejectsWhenCloseTimesVolumeSma10IsBelowTenCrore() {
    assertThat(
            filter.hasMinimumMonthlyTurnover(
                SYMBOL, monthlyCandles(MONTHLY_CLOSE, SMA10_AT_TEN_CRORE_TURNOVER - 1)))
        .isFalse();
  }

  @Test
  void passesWhenCloseTimesVolumeSma10EqualsTenCrore() {
    assertThat(
            filter.hasMinimumMonthlyTurnover(
                SYMBOL, monthlyCandles(MONTHLY_CLOSE, SMA10_AT_TEN_CRORE_TURNOVER)))
        .isTrue();
  }

  @Test
  void passesWhenCloseTimesVolumeSma10IsAboveTenCrore() {
    assertThat(
            filter.hasMinimumMonthlyTurnover(
                SYMBOL, monthlyCandles(MONTHLY_CLOSE, SMA10_AT_TEN_CRORE_TURNOVER + 1)))
        .isTrue();
  }

  @Test
  void rejectsWhenVolumeSma10CannotBeComputed() {
    assertThat(
            filter.hasMinimumMonthlyTurnover(
                SYMBOL, monthlyCandles(MONTHLY_CLOSE, SMA10_AT_TEN_CRORE_TURNOVER).subList(0, 9)))
        .isFalse();
  }

  @Test
  void rejectsWhenCloseIsNull() {
    List<StockOHLCV> candles = monthlyCandles(MONTHLY_CLOSE, SMA10_AT_TEN_CRORE_TURNOVER);
    candles.getFirst().setClose(null);

    assertThat(filter.hasMinimumMonthlyTurnover(SYMBOL, candles)).isFalse();
  }

  private static List<StockOHLCV> monthlyCandles(double close, long volume) {
    List<StockOHLCV> candles = new ArrayList<>();
    for (int i = 0; i < 10; i++) {
      candles.add(candle(SIGNAL_DATE.minusMonths(i), close, volume));
    }
    return candles;
  }

  private static StockOHLCV candle(LocalDate date, double close, long volume) {
    StockOHLCV ohlcv = new StockOHLCV();
    ohlcv.setSymbol(SYMBOL);
    ohlcv.setDate(date);
    ohlcv.setOpen(BigDecimal.valueOf(close - 1));
    ohlcv.setHigh(BigDecimal.valueOf(close + 1));
    ohlcv.setLow(BigDecimal.valueOf(close - 2));
    ohlcv.setClose(BigDecimal.valueOf(close));
    ohlcv.setVolume(volume);
    return ohlcv;
  }
}
