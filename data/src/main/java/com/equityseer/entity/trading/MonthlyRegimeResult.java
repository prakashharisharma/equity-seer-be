package com.equityseer.entity.trading;

import com.equityseer.type.MarketRegime;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MonthlyRegimeResult {

  private String symbol;
  private LocalDate signalDate;
  private LocalDate month;
  private Double close;
  private Double currentEma5;
  private Double currentEma20;
  private Double emaSeparation;
  private Double emaSlope;
  private Double currentAdx;
  private Double currentAtr;
  private boolean isBreakout;
  private MarketRegime regime;
  private boolean hasSufficientData;

  public static MonthlyRegimeResult insufficientData() {
    return MonthlyRegimeResult.builder()
        .hasSufficientData(false)
        .regime(MarketRegime.SIDEWAYS)
        .build();
  }
}
