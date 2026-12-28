package com.equityseer.entity.trading;

import com.equityseer.type.StrategyWConfirmationType;
import com.equityseer.type.StrategyWStatus;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StrategyWMatch {

  public static final String STRATEGY_NAME = "W";

  private String strategyName;
  private String symbol;
  private boolean signal;
  private boolean ema5SlopeReversal;
  private boolean closeAboveEma5;
  private boolean previousCloseBelowEma5;
  private boolean currentCloseAboveEma5;
  private StrategyWConfirmationType confirmationType;
  private LocalDate signalWeek;
  private LocalDate confirmationWeek;
  private StrategyWStatus finalStatus;
  private boolean matched;
  private boolean hasSufficientData;

  public static StrategyWMatch insufficientData() {
    return StrategyWMatch.builder()
        .strategyName(STRATEGY_NAME)
        .hasSufficientData(false)
        .matched(false)
        .signal(false)
        .build();
  }
}
