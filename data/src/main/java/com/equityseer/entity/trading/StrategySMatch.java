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
public class StrategySMatch {

  public static final String STRATEGY_NAME = "S";

  private String strategyName;
  private String symbol;
  private LocalDate week;
  private LocalDate month;
  private boolean monthlyVolatilityPassed;
  private boolean weeklyGreen;
  private boolean ema5Reclaim;
  private boolean ema5SlopeChange;
  private boolean closeAbovePrevWeekHigh;
  private boolean horizontalSupportPassed;
  private double horizontalSupport;
  private int horizontalSupportRespects;
  private long monthlyVolumeSma10;
  private boolean monthlyPostFilterPassed;
  private boolean matched;
  private boolean hasSufficientData;

  public static StrategySMatch insufficientData() {
    return StrategySMatch.builder()
        .strategyName(STRATEGY_NAME)
        .hasSufficientData(false)
        .matched(false)
        .build();
  }
}
