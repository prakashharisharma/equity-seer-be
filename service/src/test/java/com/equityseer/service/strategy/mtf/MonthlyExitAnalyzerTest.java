package com.equityseer.service.strategy.mtf;

import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.type.MonthlyEntryStrategy;
import com.equityseer.type.MonthlyExitMethod;
import java.time.LocalDate;
import java.util.EnumSet;
import org.junit.jupiter.api.Test;

class MonthlyExitAnalyzerTest {

  private final MonthlyExitAnalyzer analyzer = new MonthlyExitAnalyzer();

  @Test
  void exitA_whenMonthlyCloseBelowEma20() {
    TimeframeSnapshot snapshot = OhlcvTestData.snapshot(100, 110, 110, 100, 102, 101, 103, 104);
    OpenPosition position = position(110);
    MultiTimeframeStrategyConfig config =
        MultiTimeframeStrategyConfig.builder()
            .exitMethod(MonthlyExitMethod.CLOSE_BELOW_EMA20)
            .honorInitialStop(false)
            .build();
    assertThat(analyzer.shouldExit(snapshot, position, config, 95, 110)).isTrue();
  }

  @Test
  void exitB_whenEma5CrossesBelowEma20() {
    TimeframeSnapshot snapshot = OhlcvTestData.snapshot(100, 110, 110, 108, 105, 100, 103, 102);
    OpenPosition position = position(110);
    MultiTimeframeStrategyConfig config =
        MultiTimeframeStrategyConfig.builder()
            .exitMethod(MonthlyExitMethod.EMA5_CROSS_BELOW_EMA20)
            .honorInitialStop(false)
            .build();
    assertThat(MonthlyExitAnalyzer.ema5CrossedBelowEma20(snapshot)).isTrue();
    assertThat(analyzer.shouldExit(snapshot, position, config, 100, 110)).isTrue();
  }

  @Test
  void trailingStop_usesGapAwareOpenFill() {
    TimeframeSnapshot snapshot = OhlcvTestData.snapshot(100, 110, 80, 82, 105, 106, 100, 101);
    OpenPosition position = position(110);
    position.setHighestCloseSinceEntry(110);
    MultiTimeframeStrategyConfig config =
        MultiTimeframeStrategyConfig.builder()
            .exitMethod(MonthlyExitMethod.ATR_TRAILING_STOP)
            .honorInitialStop(false)
            .build();
    double fill = analyzer.resolveExitPrice(position, snapshot, config, 80, 70);
    assertThat(fill).isEqualTo(80.0);
  }

  private static OpenPosition position(double entry) {
    return OpenPosition.builder()
        .symbol("TCS")
        .entryDate(LocalDate.of(2026, 1, 1))
        .entryPrice(entry)
        .quantity(10)
        .initialStop(entry - 20)
        .atrAtEntry(5)
        .highestCloseSinceEntry(entry)
        .strategies(EnumSet.of(MonthlyEntryStrategy.EMA_BULLISH_CROSSOVER))
        .build();
  }
}
