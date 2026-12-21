package com.equityseer.service.strategy.mtf;

import com.equityseer.type.MonthlyEntryStrategy;
import java.time.LocalDate;
import java.util.EnumSet;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class PendingEntry {
  private final String symbol;
  private final LocalDate signalDate;
  private final EnumSet<MonthlyEntryStrategy> strategies;
  private final double atr;
  private final double rankSlope;
  private final double rankAdx;
}
