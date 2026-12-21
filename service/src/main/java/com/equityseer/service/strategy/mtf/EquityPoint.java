package com.equityseer.service.strategy.mtf;

import java.time.LocalDate;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class EquityPoint {
  private final LocalDate date;
  private final double equity;
  private final double invested;
  private final double cash;
}
