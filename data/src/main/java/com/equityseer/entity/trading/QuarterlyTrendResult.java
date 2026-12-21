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
public class QuarterlyTrendResult {

  private String symbol;
  private LocalDate signalDate;
  private LocalDate quarter;
  private Double close;
  private Double currentEma5;
  private Double currentEma20;
  private Double emaSlope;
  private Double currentAdx;
  private boolean closeAboveEma5;
  private boolean ema5AboveEma20;
  private boolean emaSlopePositive;
  private boolean adxAboveThreshold;
  private boolean isBullish;
  private boolean hasSufficientData;

  public static QuarterlyTrendResult insufficientData() {
    return QuarterlyTrendResult.builder().hasSufficientData(false).isBullish(false).build();
  }
}
