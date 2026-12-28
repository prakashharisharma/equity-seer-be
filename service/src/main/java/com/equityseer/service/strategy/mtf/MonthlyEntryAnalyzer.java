package com.equityseer.service.strategy.mtf;

import com.equityseer.type.MonthlyEntryStrategy;
import java.util.EnumSet;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component("mtfMonthlyEntryAnalyzer")
public class MonthlyEntryAnalyzer {

  public EnumSet<MonthlyEntryStrategy> evaluate(
      TimeframeSnapshot snapshot, MultiTimeframeStrategyConfig config) {
    EnumSet<MonthlyEntryStrategy> matches = EnumSet.noneOf(MonthlyEntryStrategy.class);
    if (snapshot == null) {
      return matches;
    }
    Set<MonthlyEntryStrategy> enabled = config.getEnabledEntries();
    if (enabled.contains(MonthlyEntryStrategy.EMA_BULLISH_CROSSOVER)
        && isBullishCrossover(snapshot, config)) {
      matches.add(MonthlyEntryStrategy.EMA_BULLISH_CROSSOVER);
    }
    if (enabled.contains(MonthlyEntryStrategy.BULLISH_REVERSAL)
        && isBullishReversal(snapshot, config)) {
      matches.add(MonthlyEntryStrategy.BULLISH_REVERSAL);
    }
    if (enabled.contains(MonthlyEntryStrategy.BULLISH_CONTINUATION)
        && isBullishContinuation(snapshot)) {
      matches.add(MonthlyEntryStrategy.BULLISH_CONTINUATION);
    }
    return matches;
  }

  public boolean isBullishCrossover(TimeframeSnapshot s, MultiTimeframeStrategyConfig config) {
    boolean crossed =
        s.getPrevEma5() <= s.getPrevEma20()
            && s.getEma5() > s.getEma20()
            && s.close() > s.getEma5();
    if (!crossed) {
      return false;
    }
    if (config.isCrossoverRequireGreenCandle() && !s.isGreen()) {
      return false;
    }
    return !config.isCrossoverRequirePositiveSlope()
        || s.emaSlopePercent() > config.getMinPositiveSlopePct();
  }

  public boolean isBullishReversal(TimeframeSnapshot s, MultiTimeframeStrategyConfig config) {
    boolean reversal = s.previousIsRed() && s.isGreen() && s.close() > s.getEma5();
    if (!reversal) {
      return false;
    }
    return !config.isReversalRequirePositiveSlope()
        || s.emaSlopePercent() > config.getMinPositiveSlopePct();
  }

  public boolean isBullishContinuation(TimeframeSnapshot s) {
    return s.getPrevEma5() > s.getPrevEma20()
        && s.prevClose() < s.getPrevEma5()
        && s.isGreen()
        && s.close() > s.getEma5();
  }
}
