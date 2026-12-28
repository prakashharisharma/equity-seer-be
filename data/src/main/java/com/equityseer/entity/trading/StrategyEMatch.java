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
public class StrategyEMatch {

  private String symbol;
  private LocalDate candleDate;
  private double close;
  private double open;
  private double prevClose;
  private double ema5;
  private double prevEma5;
  private double prevPrevEma5;
  private String supports;
  private double supportPrice;
  private int confidence;
  private boolean matched;
  private boolean hasSufficientData;
  private String weeklyStatus;
  private LocalDate weeklyDate;
  private double weeklyClose;
  private double weeklyLow;
  private double weeklyEma5;
  private double weeklyPrevEma5;

  public static StrategyEMatch insufficientData() {
    return StrategyEMatch.builder().hasSufficientData(false).matched(false).build();
  }
}
