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
public class EmaTurnMatch {

  private String symbol;
  private LocalDate candleDate;
  private double close;
  private double open;
  private double ema5;
  private double prevEma5;
  private boolean matched;
  private boolean hasSufficientData;

  public static EmaTurnMatch insufficientData() {
    return EmaTurnMatch.builder().hasSufficientData(false).matched(false).build();
  }
}
