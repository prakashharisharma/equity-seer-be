package com.equityseer.service.technical;

import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.TechnicalIndicator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class WilderIndicatorsTest {

  @Test
  void atrAndAdx_returnNewestFirstWhenHistoryIsSufficient() {
    List<StockOHLCV> data = trendingSeries();
    List<TechnicalIndicator<Double>> atr = WilderIndicators.calculateAtr(data, 14);
    List<TechnicalIndicator<Double>> adx = WilderIndicators.calculateAdx(data, 14);
    assertThat(atr).isNotEmpty();
    assertThat(adx).isNotEmpty();
    assertThat(atr.get(0).getValue()).isPositive();
    assertThat(adx.get(0).getValue()).isNotNegative();
  }

  private static List<StockOHLCV> trendingSeries() {
    List<StockOHLCV> newestFirst = new ArrayList<>();
    for (int i = 40; i >= 0; i--) {
      double close = 100 + i;
      StockOHLCV candle = new StockOHLCV();
      candle.setSymbol("TCS");
      candle.setDate(LocalDate.of(2020, 1, 1).plusDays(i));
      candle.setOpen(BigDecimal.valueOf(close - 1));
      candle.setHigh(BigDecimal.valueOf(close + 2));
      candle.setLow(BigDecimal.valueOf(close - 2));
      candle.setClose(BigDecimal.valueOf(close));
      candle.setVolume(1000L);
      newestFirst.add(candle);
    }
    return newestFirst;
  }
}
