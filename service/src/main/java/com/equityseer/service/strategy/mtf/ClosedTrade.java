package com.equityseer.service.strategy.mtf;

import com.equityseer.type.MonthlyEntryStrategy;
import java.time.LocalDate;
import java.util.EnumSet;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class ClosedTrade {
  private final String symbol;
  private final LocalDate signalDate;
  private final LocalDate entryDate;
  private final LocalDate exitDate;
  private final double entryPrice;
  private final double exitPrice;
  private final long quantity;
  private final double pnl;
  private final double costs;
  private final int holdingMonths;
  private final EnumSet<MonthlyEntryStrategy> strategies;
}
