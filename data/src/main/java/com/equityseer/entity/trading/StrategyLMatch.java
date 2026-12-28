package com.equityseer.entity.trading;

import com.equityseer.type.StrategyLStatus;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StrategyLMatch {

  public static final String STRATEGY_NAME = "L";

  private String strategyName;
  private String symbol;
  private boolean yearlyPassed;
  private boolean quarterlyPassed;
  private boolean monthlySeparationPassed;
  private boolean monthlySignal;
  private boolean weeklyConfirmed;
  private LocalDate signalMonth;
  private LocalDate confirmationWeek;
  private LocalDate executionDate;
  private StrategyLStatus status;
  private boolean matched;
  private boolean hasSufficientData;
  private double monthlySeparation;
  private double weeklyAtr;

  public static StrategyLMatch insufficientData() {
    return StrategyLMatch.builder()
        .strategyName(STRATEGY_NAME)
        .hasSufficientData(false)
        .matched(false)
        .build();
  }
}
