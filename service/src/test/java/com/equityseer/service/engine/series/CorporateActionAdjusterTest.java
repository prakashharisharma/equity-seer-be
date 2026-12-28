package com.equityseer.service.engine.series;

import static com.equityseer.service.engine.EngineTestData.candle;
import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.entity.stock.StockOHLCV;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class CorporateActionAdjusterTest {

  @Test
  void scalesCandlesBeforeEachActionByItsRatio() {
    List<StockOHLCV> daily =
        List.of(
            candle(LocalDate.of(2026, 1, 1), 400, 420, 380, 400, 10),
            candle(LocalDate.of(2026, 1, 2), 200, 210, 190, 200, 20),
            candle(LocalDate.of(2026, 1, 5), 200, 220, 195, 200, 20),
            candle(LocalDate.of(2026, 1, 6), 100, 105, 95, 100, 40));

    List<StockOHLCV> adjusted = CorporateActionAdjuster.backAdjust(daily, 0.60, 1.80);

    assertThat(adjusted)
        .extracting(c -> c.getClose().doubleValue())
        .containsExactly(100.0, 100.0, 100.0, 100.0);
    assertThat(adjusted.get(0).getHigh().doubleValue()).isEqualTo(105.0);
    assertThat(adjusted.get(0).getVolume()).isEqualTo(40L);
    assertThat(adjusted.get(3)).isSameAs(daily.get(3));
    assertThat(daily.get(0).getClose().doubleValue()).isEqualTo(400.0);
  }

  @Test
  void returnsInputWhenNoActionIsSuspected() {
    List<StockOHLCV> daily =
        List.of(
            candle(LocalDate.of(2026, 1, 1), 100, 101, 99, 100, 1),
            candle(LocalDate.of(2026, 1, 2), 100, 102, 98, 101, 1));

    assertThat(CorporateActionAdjuster.backAdjust(daily, 0.60, 1.80)).isSameAs(daily);
  }
}
