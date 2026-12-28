package com.equityseer.service.strategy.mtf;

import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.type.MonthlyEntryStrategy;
import java.time.LocalDate;
import java.util.EnumSet;
import org.junit.jupiter.api.Test;

class PortfolioAndRiskTest {

  @Test
  void positionSizing_usesEquityRiskAndStopDistance() {
    RiskManagementService risk = new RiskManagementService();
    MultiTimeframeStrategyConfig config = MultiTimeframeStrategyConfig.builder().build();
    long qty = risk.quantity(100_000, 100, 90, config, 100_000, 0);
    assertThat(qty).isEqualTo(100L);
  }

  @Test
  void positionSizing_returnsZeroWhenDuplicateCapacityExceeded() {
    RiskManagementService risk = new RiskManagementService();
    MultiTimeframeStrategyConfig config =
        MultiTimeframeStrategyConfig.builder().maxHoldings(1).build();
    assertThat(risk.quantity(100_000, 100, 90, config, 100_000, 1)).isEqualTo(0L);
  }

  @Test
  void portfolio_rejectsDuplicateSymbol() {
    PortfolioPositionManager manager = new PortfolioPositionManager(100_000);
    OpenPosition first = position("TCS", 100, 10);
    OpenPosition second = position("TCS", 110, 10);
    assertThat(manager.open(first, 0)).isTrue();
    assertThat(manager.open(second, 0)).isFalse();
    assertThat(manager.openCount()).isEqualTo(1);
  }

  @Test
  void initialStop_isEntryMinusTwoAtr() {
    RiskManagementService risk = new RiskManagementService();
    MultiTimeframeStrategyConfig config = MultiTimeframeStrategyConfig.builder().build();
    assertThat(risk.initialStop(100, 5, config)).isEqualTo(90.0);
  }

  private static OpenPosition position(String symbol, double price, long qty) {
    return OpenPosition.builder()
        .symbol(symbol)
        .signalDate(LocalDate.of(2026, 6, 30))
        .entryDate(LocalDate.of(2026, 7, 1))
        .entryPrice(price)
        .quantity(qty)
        .initialStop(price - 10)
        .atrAtEntry(5)
        .highestCloseSinceEntry(price)
        .strategies(EnumSet.of(MonthlyEntryStrategy.BULLISH_REVERSAL))
        .build();
  }
}
