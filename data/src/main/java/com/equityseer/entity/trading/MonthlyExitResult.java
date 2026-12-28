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
public class MonthlyExitResult {

  private String symbol;
  private LocalDate signalDate;
  private LocalDate month;
  private Double curClose;
  private Double curEma5;
  private Double curEma20;
  private Double prevEma5;
  private Double prevEma20;
  private Double currentAtr;
  private Double stopLoss;
  private Double trailingStop;
  private boolean exitA;
  private boolean exitB;
  private boolean exitC;
  private boolean shouldExit;
  private boolean hasSufficientData;

  public static MonthlyExitResult insufficientData() {
    return MonthlyExitResult.builder().hasSufficientData(false).shouldExit(false).build();
  }
}
