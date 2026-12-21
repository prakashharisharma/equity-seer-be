package com.equityseer.service.strategy.mtf;

import com.equityseer.type.MonthlyEntryStrategy;
import java.time.LocalDate;
import java.util.EnumSet;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Builder
public class OpenPosition {
  private String symbol;
  private LocalDate signalDate;
  private LocalDate entryDate;
  private double entryPrice;
  private long quantity;
  private double initialStop;
  private double atrAtEntry;
  private double highestCloseSinceEntry;

  @Builder.Default
  private EnumSet<MonthlyEntryStrategy> strategies = EnumSet.noneOf(MonthlyEntryStrategy.class);
}
