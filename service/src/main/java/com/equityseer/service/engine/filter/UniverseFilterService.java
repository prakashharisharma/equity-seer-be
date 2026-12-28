package com.equityseer.service.engine.filter;

import com.equityseer.config.engine.UniverseConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.SuspectedCorporateAction;
import com.equityseer.modal.engine.UniverseCheck;
import com.equityseer.service.engine.series.CorporateActionDetector;
import com.equityseer.service.engine.series.PointInTimeSeries;
import com.equityseer.type.TimeFrame;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/** Liquidity, price, history and data-quality checks for one stock as of a weekly close. */
@Service
public class UniverseFilterService {

  private static final int MAX_DAYS_WITHOUT_TRADE = 10;

  public UniverseCheck check(PointInTimeSeries series, LocalDate asOf, UniverseConfig config) {
    List<String> reasons = new ArrayList<>();
    List<StockOHLCV> sessions =
        series.completed(TimeFrame.DAILY, asOf, config.getTradedValueLookbackSessions());
    List<StockOHLCV> weeks = series.completed(TimeFrame.WEEKLY, asOf);
    if (sessions.isEmpty()) {
      return new UniverseCheck(
          series.symbol(), asOf, false, 0, 0, 0, weeks.size(), null, List.of("no trading data"));
    }
    double lastClose = sessions.get(0).getClose().doubleValue();
    double tradedValue = averageTradedValue(sessions);
    double weeklyVolume = averageVolume(weeks, config.getWeeklyVolumeLookbackWeeks());
    if (sessions.get(0).getDate().isBefore(asOf.minusDays(MAX_DAYS_WITHOUT_TRADE))) {
      reasons.add("no trade in the last " + MAX_DAYS_WITHOUT_TRADE + " days (suspended?)");
    }
    if (tradedValue < config.getMinAvgDailyTradedValue()) {
      reasons.add(String.format("avg daily traded value %.0f below minimum", tradedValue));
    }
    if (weeklyVolume < config.getMinAvgWeeklyVolume()) {
      reasons.add(String.format("avg weekly volume %.0f below minimum", weeklyVolume));
    }
    if (lastClose < config.getMinPrice()) {
      reasons.add(String.format("price %.2f below minimum", lastClose));
    }
    if (weeks.size() < config.getMinHistoryWeeks()) {
      reasons.add(weeks.size() + " weeks of history, need " + config.getMinHistoryWeeks());
    }
    if (config.isSpreadFilterEnabled()) {
      reasons.add("spread filter enabled but no bid/ask data is available");
    }
    LocalDate action = recentSuspectedAction(series, asOf, config);
    if (action != null) {
      reasons.add("suspected unadjusted split/bonus on " + action);
    }
    return new UniverseCheck(
        series.symbol(),
        asOf,
        reasons.isEmpty(),
        tradedValue,
        weeklyVolume,
        lastClose,
        weeks.size(),
        action,
        reasons);
  }

  /** Latest suspected corporate action inside the exclusion window ending at {@code asOf}. */
  static LocalDate recentSuspectedAction(
      PointInTimeSeries series, LocalDate asOf, UniverseConfig config) {
    List<SuspectedCorporateAction> actions =
        series.cached(
            "corporateActions:"
                + config.getSuspectedActionMaxOvernightRatio()
                + ":"
                + config.getSuspectedActionMinOvernightRatio(),
            () ->
                CorporateActionDetector.detect(
                    series.dailyChronological(),
                    config.getSuspectedActionMaxOvernightRatio(),
                    config.getSuspectedActionMinOvernightRatio()));
    LocalDate windowStart = asOf.minusWeeks(config.getCorporateActionExclusionWeeks());
    LocalDate latest = null;
    for (SuspectedCorporateAction action : actions) {
      if (!action.date().isBefore(windowStart) && !action.date().isAfter(asOf)) {
        latest = action.date();
      }
    }
    return latest;
  }

  private static double averageTradedValue(List<StockOHLCV> sessions) {
    double sum = 0.0;
    for (StockOHLCV session : sessions) {
      sum += session.getClose().doubleValue() * session.getVolume();
    }
    return sum / sessions.size();
  }

  private static double averageVolume(List<StockOHLCV> weeksNewestFirst, int lookback) {
    int count = Math.min(lookback, weeksNewestFirst.size());
    if (count <= 0) {
      return 0.0;
    }
    double sum = 0.0;
    for (int i = 0; i < count; i++) {
      sum += weeksNewestFirst.get(i).getVolume();
    }
    return sum / count;
  }
}
