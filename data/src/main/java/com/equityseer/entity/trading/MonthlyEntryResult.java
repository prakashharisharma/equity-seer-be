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
public class MonthlyEntryResult {

  private String symbol;
  private LocalDate signalDate;
  private LocalDate month;
  private Double curClose;
  private Double curOpen;
  private Double prevClose;
  private Double prevOpen;
  private Double curEma5;
  private Double curEma20;
  private Double prevEma5;
  private Double prevEma20;
  private Double emaSlope;
  private boolean isGreenCandle;
  private Set<MonthlyEntryStrategy> triggeredStrategies;
  private boolean hasEntrySignal;
  private boolean hasSufficientData;

  public static MonthlyEntryResult insufficientData() {
    return MonthlyEntryResult.builder().hasSufficientData(false).hasEntrySignal(false).build();
  }
}
