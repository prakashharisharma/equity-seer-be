package com.equityseer.service.engine.series;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.SuspectedCorporateAction;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.experimental.UtilityClass;

/**
 * Back-adjusts daily candles for the overnight jumps flagged by {@link CorporateActionDetector}.
 * Every candle before a suspected action is scaled by that action's ratio (open over previous
 * close), so earlier prices line up with the prices after it. Returns new candles and leaves the
 * input untouched.
 */
@UtilityClass
public class CorporateActionAdjuster {

  private static final int PRICE_SCALE = 4;

  /**
   * @param dailyChronological daily candles in date order
   * @param maxDropRatio open/previous close at or below this looks like a split or bonus
   * @param minRiseRatio open/previous close at or above this looks like a consolidation
   */
  public static List<StockOHLCV> backAdjust(
      List<StockOHLCV> dailyChronological, double maxDropRatio, double minRiseRatio) {
    List<SuspectedCorporateAction> actions =
        CorporateActionDetector.detect(dailyChronological, maxDropRatio, minRiseRatio);
    if (actions.isEmpty()) {
      return dailyChronological == null ? List.of() : dailyChronological;
    }
    List<StockOHLCV> adjusted = new ArrayList<>(dailyChronological.size());
    double factor = 1.0;
    int next = actions.size() - 1;
    for (int i = dailyChronological.size() - 1; i >= 0; i--) {
      StockOHLCV candle = dailyChronological.get(i);
      adjusted.add(factor == 1.0 ? candle : scaled(candle, factor));
      if (next >= 0 && actions.get(next).date().equals(candle.getDate())) {
        factor *= actions.get(next).ratio();
        next--;
      }
    }
    Collections.reverse(adjusted);
    return adjusted;
  }

  private static StockOHLCV scaled(StockOHLCV candle, double factor) {
    BigDecimal multiplier = BigDecimal.valueOf(factor);
    StockOHLCV copy = new StockOHLCV();
    copy.setSymbol(candle.getSymbol());
    copy.setDate(candle.getDate());
    copy.setOpen(scale(candle.getOpen(), multiplier));
    copy.setHigh(scale(candle.getHigh(), multiplier));
    copy.setLow(scale(candle.getLow(), multiplier));
    copy.setClose(scale(candle.getClose(), multiplier));
    copy.setVolume(candle.getVolume() == null ? null : Math.round(candle.getVolume() / factor));
    return copy;
  }

  private static BigDecimal scale(BigDecimal price, BigDecimal multiplier) {
    return price == null
        ? null
        : price.multiply(multiplier).setScale(PRICE_SCALE, RoundingMode.HALF_UP);
  }
}
