package com.equityseer.entity.trading;

import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StrategyFMatch {

  private String symbol;
  private LocalDate weekDate;
  private double weekClose;
  private double weekEma10;
  private double weekEma20;
  private double prevWeekEma10;
  private LocalDate monthlyDate;
  private double monthlyClose;
  private double monthlyEma10;
  private double monthlyEma20;
  private int yearlyYear;
  private double yearlyClose;
  private double yearlyOpen;
  private double priorYearClose;
  private boolean marketBullish;
  private double score;
  private double stopLossPercent;
  private String exitRule;
  private boolean matched;
  private boolean hasSufficientData;

  public static StrategyFMatch insufficientData() {
    return StrategyFMatch.builder().hasSufficientData(false).matched(false).build();
  }
}
