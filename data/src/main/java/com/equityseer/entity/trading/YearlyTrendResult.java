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
public class YearlyTrendResult {

  private String symbol;
  private LocalDate signalDate;
  private Integer year;
  private Double close;
  private Double currentEma5;
  private Double currentEma20;
  private Double emaSlope;
  private boolean closeAboveEma5;
  private boolean ema5AboveEma20;
  private boolean emaSlopePositive;
  private boolean isBullish;
  private boolean hasSufficientData;

  public static YearlyTrendResult insufficientData() {
    return YearlyTrendResult.builder().hasSufficientData(false).isBullish(false).build();
  }
}
