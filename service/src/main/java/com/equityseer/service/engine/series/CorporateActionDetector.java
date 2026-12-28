package com.equityseer.service.engine.series;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.SuspectedCorporateAction;
import java.util.ArrayList;
import java.util.List;
import lombok.experimental.UtilityClass;

/**
 * Flags overnight jumps that look like unadjusted splits, bonuses or consolidations. Prices in the
 * database are not adjusted, so periods around these dates are excluded rather than traded on.
 * Small bonus ratios (for example 1:4, about 0.8) fall inside normal volatility and are not caught.
 */
@UtilityClass
public class CorporateActionDetector {

  /**
   * @param dailyChronological daily candles in date order
   * @param maxDropRatio open/previous close at or below this looks like a split or bonus
   * @param minRiseRatio open/previous close at or above this looks like a consolidation
   */
  public static List<SuspectedCorporateAction> detect(
      List<StockOHLCV> dailyChronological, double maxDropRatio, double minRiseRatio) {
    List<SuspectedCorporateAction> actions = new ArrayList<>();
    if (dailyChronological == null) {
      return actions;
    }
    for (int i = 1; i < dailyChronological.size(); i++) {
      double previousClose = dailyChronological.get(i - 1).getClose().doubleValue();
      if (previousClose <= 0) {
        continue;
      }
      StockOHLCV candle = dailyChronological.get(i);
      double openRatio = candle.getOpen().doubleValue() / previousClose;
      double closeRatio = candle.getClose().doubleValue() / previousClose;
      boolean drop = openRatio <= maxDropRatio && closeRatio <= maxDropRatio;
      boolean rise = openRatio >= minRiseRatio && closeRatio >= minRiseRatio;
      if (drop || rise) {
        actions.add(new SuspectedCorporateAction(candle.getDate(), openRatio));
      }
    }
    return actions;
  }
}
