package com.equityseer.service.stock;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class QuarterStartTest {

  @Test
  void quarterStart_mapsJulyToApril() {
    assertThat(StockOHLCVServiceImpl.quarterStart(LocalDate.of(2026, 7, 15)))
        .isEqualTo(LocalDate.of(2026, 4, 1));
  }
}
