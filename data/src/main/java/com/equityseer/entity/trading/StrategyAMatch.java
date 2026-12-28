package com.equityseer.entity.trading;

import com.equityseer.type.StrategyAConfirmationType;
import com.equityseer.type.TimeFrame;
import java.time.LocalDate;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StrategyAMatch {

  public static final String STRATEGY_NAME = "A";

  private String strategyName;
  private String symbol;
  private TimeFrame timeFrame;
  private LocalDate candleDate;
  private double close;
  private double gainPct;
  private StrategyAConfirmationType confirmation;
  private boolean currentVolumeAboveSma10;
  private boolean prevVolumeAboveSma10;
  private boolean prevEma5Reclaim;
  private boolean prevEma5SlopeChange;
  private List<String> supports;
  private double supportPrice;
  private int supportRespects;
  private long monthlyVolumeSma10;
  private boolean monthlyVolumePassed;
  private boolean matched;
  private boolean hasSufficientData;

  public static StrategyAMatch insufficientData() {
    return StrategyAMatch.builder()
        .strategyName(STRATEGY_NAME)
        .hasSufficientData(false)
        .matched(false)
        .build();
  }
}
