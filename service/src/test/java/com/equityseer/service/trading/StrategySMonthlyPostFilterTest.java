package com.equityseer.service.trading;

import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.TechnicalIndicator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class StrategySMonthlyPostFilterTest {

  @Test
  void volumePassesWhenAboveSmaOrRisingOrExpanded() {
    StockOHLCV current = candle(200, 100);
    StockOHLCV previous = candle(200, 90);
    assertThat(StrategySMonthlyPostFilter.volumeRule(current, previous, sma(150, 160))).isTrue();
    assertThat(StrategySMonthlyPostFilter.volumeRule(candle(100, 100), previous, sma(120, 110)))
        .isTrue();
    assertThat(StrategySMonthlyPostFilter.volumeRule(candle(160, 100), previous, sma(200, 210)))
        .isTrue();
    assertThat(StrategySMonthlyPostFilter.volumeRule(candle(100, 100), previous, sma(200, 210)))
        .isFalse();
  }

  private static List<TechnicalIndicator<Long>> sma(long current, long previous) {
    TechnicalIndicator<Long> first = new TechnicalIndicator<>();
    first.setValue(current);
    TechnicalIndicator<Long> second = new TechnicalIndicator<>();
    second.setValue(previous);
    return List.of(first, second);
  }

  private static StockOHLCV candle(long volume, double close) {
    StockOHLCV candle = new StockOHLCV();
    candle.setDate(LocalDate.of(2026, 2, 1));
    candle.setOpen(BigDecimal.valueOf(close - 1));
    candle.setClose(BigDecimal.valueOf(close));
    candle.setVolume(volume);
    return candle;
  }
}
