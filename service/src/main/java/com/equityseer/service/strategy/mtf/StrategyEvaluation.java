package com.equityseer.service.strategy.mtf;

import com.equityseer.type.MonthlyEntryStrategy;
import com.equityseer.type.TradingSignal;
import java.time.LocalDate;
import java.util.EnumSet;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class StrategyEvaluation {
  private final String symbol;
  private final LocalDate signalDate;
  private final TradingSignal signal;
  private final boolean yearlyBullish;
  private final boolean quarterlyBullish;
  private final boolean monthlyFilterPassed;
  private final EnumSet<MonthlyEntryStrategy> matchingStrategies;
  private final TimeframeSnapshot monthly;
  private final TrendFilterResult yearlyTrend;
  private final TrendFilterResult quarterlyTrend;
  private final RegimeResult monthlyRegime;

  public boolean isBuy() {
    return signal == TradingSignal.BUY || signal == TradingSignal.STRONG_BUY;
  }
}
