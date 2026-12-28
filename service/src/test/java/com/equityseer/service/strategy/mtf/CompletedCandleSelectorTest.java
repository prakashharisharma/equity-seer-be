package com.equityseer.service.strategy.mtf;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class CompletedCandleSelectorTest {

  @Test
  void julySignal_usesCompletedJulyMonthPriorQuarterAndPriorYear() {
    LocalDate julyEnd = LocalDate.of(2026, 7, 31);
    assertThat(CompletedCandleSelector.completedMonthlyEnd(julyEnd)).isEqualTo(julyEnd);
    assertThat(CompletedCandleSelector.completedQuarterlyEnd(julyEnd, false))
        .isEqualTo(LocalDate.of(2026, 6, 30));
    assertThat(CompletedCandleSelector.completedYearlyEnd(julyEnd, false))
        .isEqualTo(LocalDate.of(2025, 12, 31));
  }

  @Test
  void midMonth_usesPreviousCompletedMonth() {
    LocalDate midJuly = LocalDate.of(2026, 7, 15);
    assertThat(CompletedCandleSelector.completedMonthlyEnd(midJuly))
        .isEqualTo(LocalDate.of(2026, 6, 30));
  }

  @Test
  void decemberSignal_usesCompletedYearAndQuarter() {
    LocalDate dec = LocalDate.of(2026, 12, 31);
    assertThat(CompletedCandleSelector.completedQuarterlyEnd(dec, false)).isEqualTo(dec);
    assertThat(CompletedCandleSelector.completedYearlyEnd(dec, false)).isEqualTo(dec);
  }

  @Test
  void runningMode_usesCurrentCompletedMonthForHigherTimeframes() {
    LocalDate julyEnd = LocalDate.of(2026, 7, 31);
    assertThat(CompletedCandleSelector.completedQuarterlyEnd(julyEnd, true)).isEqualTo(julyEnd);
    assertThat(CompletedCandleSelector.completedYearlyEnd(julyEnd, true)).isEqualTo(julyEnd);
  }
}
