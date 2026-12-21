package com.equityseer.entity.trading;

import com.equityseer.type.MonthlyEntryStrategy;
import java.time.LocalDate;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BacktestExperiment {

  private String id;
  private String name;
  private String description;
  private Set<MonthlyEntryStrategy> enabledStrategies;
  private boolean useMonthlyEmaSlopeFilter;
  private boolean useMonthlyAdxFilter;
  private LocalDate startDate;
  private LocalDate endDate;
  private double initialCapital;
  private int maxSimultaneousHoldings;
  private String exitStrategy; // "A", "B", "C", or combination
}
