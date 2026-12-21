package com.equityseer.service.strategy.mtf;

import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.type.MarketRegime;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class MonthlyRegimeAnalyzerTest {

  private final MonthlyRegimeAnalyzer analyzer = new MonthlyRegimeAnalyzer();
  private final MultiTimeframeStrategyConfig config =
      MultiTimeframeStrategyConfig.builder().build();

  @Test
  void emaSeparation_isIndependentMeasurement() {
    TimeframeSnapshot snapshot = OhlcvTestData.snapshot(100, 99, 100, 100, 100.5, 101, 100, 100);
    RegimeResult result = analyzer.analyze(snapshot, config);
    assertThat(result.getEmaSeparationPercent()).isGreaterThan(0);
  }

  @Test
  void lowSeparationAndFlatSlope_classifiesSidewaysNotAutomaticallyBearish() {
    TimeframeSnapshot snapshot =
        OhlcvTestData.snapshot(100, 100, 100, 100.2, 100, 100.05, 100, 100, 10, 2);
    RegimeResult result = analyzer.analyze(snapshot, config);
    assertThat(result.getRegime()).isEqualTo(MarketRegime.SIDEWAYS);
  }

  @Test
  void previousHighLookback_excludesCurrentCandle() {
    List<StockOHLCV> candles = new ArrayList<>();
    candles.add(OhlcvTestData.candle("TCS", LocalDate.of(2026, 1, 1), 10, 200, 10, 150, 1000));
    for (int i = 1; i <= 12; i++) {
      candles.add(OhlcvTestData.candle("TCS", LocalDate.of(2025, i, 1), 10, 50, 10, 40, 1000));
    }
    double high = MonthlyRegimeAnalyzer.previousHigh(candles, 12);
    assertThat(high).isEqualTo(50.0);
  }

  @Test
  void breakout_requiresCloseAbovePriorTwelveMonthHigh() {
    List<StockOHLCV> candles = new ArrayList<>();
    candles.add(OhlcvTestData.candle("TCS", LocalDate.of(2026, 1, 1), 10, 60, 10, 55, 1000));
    for (int i = 1; i <= 12; i++) {
      candles.add(OhlcvTestData.candle("TCS", LocalDate.of(2025, i, 1), 10, 50, 10, 40, 1000));
    }
    TimeframeSnapshot snapshot =
        TimeframeSnapshot.builder()
            .current(candles.get(0))
            .previous(candles.get(1))
            .ema5(60)
            .prevEma5(58)
            .ema20(50)
            .prevEma20(49)
            .adx(30)
            .newestFirst(candles)
            .build();
    RegimeResult result = analyzer.analyze(snapshot, config);
    assertThat(result.isMonthlyBreakout()).isTrue();
  }
}
