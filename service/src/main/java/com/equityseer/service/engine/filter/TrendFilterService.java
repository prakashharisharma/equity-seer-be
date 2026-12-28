package com.equityseer.service.engine.filter;

import com.equityseer.config.engine.TrendFilterConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.IndicatorValues;
import com.equityseer.modal.engine.TrendAssessment;
import com.equityseer.service.engine.indicator.IndicatorSeries;
import com.equityseer.type.TimeFrame;
import com.equityseer.type.engine.TrendDirection;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Yearly and quarterly trend on the latest completed candle.
 *
 * <p>Bullish: close &gt; EMA5, EMA5 &gt; slow EMA and EMA5 above the previous candle's EMA5;
 * bearish mirrors every comparison. The yearly slow EMA is EMA20, falling back to EMA10 when there
 * are too few completed years. The quarterly slow EMA is always EMA20, with an optional ADX floor.
 */
@Service
public class TrendFilterService {

  private static final int EMA_SHORT = 10;
  private static final int EMA_MEDIUM = 20;

  public TrendAssessment yearly(
      List<StockOHLCV> completedYearly, IndicatorSeries series, TrendFilterConfig config) {
    Inputs inputs = inputs(TimeFrame.YEARLY, completedYearly, series);
    if (inputs.missing() != null) {
      return TrendAssessment.insufficient(TimeFrame.YEARLY, inputs.missing());
    }
    IndicatorValues current = inputs.current();
    int slowPeriod = yearlySlowPeriod(current, config);
    if (slowPeriod == 0) {
      return TrendAssessment.insufficient(
          TimeFrame.YEARLY, "yearly EMA20/EMA10 need more completed years");
    }
    List<String> reasons = new ArrayList<>();
    boolean bullishEma = yearlyEmaCondition(current, slowPeriod, config, true, reasons);
    boolean bearishEma = yearlyEmaCondition(current, slowPeriod, config, false, reasons);
    TrendDirection direction = direction(inputs, bullishEma, bearishEma, true, reasons);
    return assessment(TimeFrame.YEARLY, inputs, direction, true, slowPeriod, reasons);
  }

  public TrendAssessment quarterly(
      List<StockOHLCV> completedQuarterly, IndicatorSeries series, TrendFilterConfig config) {
    Inputs inputs = inputs(TimeFrame.QUARTERLY, completedQuarterly, series);
    if (inputs.missing() != null) {
      return TrendAssessment.insufficient(TimeFrame.QUARTERLY, inputs.missing());
    }
    IndicatorValues current = inputs.current();
    if (current.emaMedium() == null) {
      return TrendAssessment.insufficient(
          TimeFrame.QUARTERLY, "quarterly EMA20 needs more completed quarters");
    }
    List<String> reasons = new ArrayList<>();
    boolean adxPassed = quarterlyAdxPassed(current, config, reasons);
    boolean bullishEma = current.emaFast() > current.emaMedium();
    boolean bearishEma = current.emaFast() < current.emaMedium();
    reasons.add(String.format("EMA5 %.2f vs EMA20 %.2f", current.emaFast(), current.emaMedium()));
    TrendDirection direction = direction(inputs, bullishEma, bearishEma, adxPassed, reasons);
    return assessment(TimeFrame.QUARTERLY, inputs, direction, adxPassed, EMA_MEDIUM, reasons);
  }

  private static int yearlySlowPeriod(IndicatorValues current, TrendFilterConfig config) {
    if (current.emaMedium() != null) {
      return EMA_MEDIUM;
    }
    boolean fallback =
        config.isYearlyFallbackToShortEma() || config.isYearlyAlternativeEmaCondition();
    return fallback && current.emaShort() != null ? EMA_SHORT : 0;
  }

  private static boolean yearlyEmaCondition(
      IndicatorValues current,
      int slowPeriod,
      TrendFilterConfig config,
      boolean bullish,
      List<String> reasons) {
    double fast = current.emaFast();
    if (config.isYearlyAlternativeEmaCondition()) {
      boolean versusMedium =
          current.emaMedium() != null && beyond(fast, current.emaMedium(), bullish);
      boolean versusShort = current.emaShort() != null && beyond(fast, current.emaShort(), bullish);
      if (bullish) {
        reasons.add("alternative EMA condition: EMA5 vs EMA20 or EMA10");
      }
      return versusMedium || versusShort;
    }
    double slow = slowPeriod == EMA_MEDIUM ? current.emaMedium() : current.emaShort();
    if (bullish) {
      reasons.add(String.format("EMA5 %.2f vs EMA%d %.2f", fast, slowPeriod, slow));
    }
    return beyond(fast, slow, bullish);
  }

  private static boolean quarterlyAdxPassed(
      IndicatorValues current, TrendFilterConfig config, List<String> reasons) {
    if (!config.isQuarterlyAdxFilterEnabled()) {
      return true;
    }
    if (current.adx() == null) {
      reasons.add("quarterly ADX unavailable (short history)");
      return config.isAllowInsufficientHistory();
    }
    boolean passed = current.adx() > config.getQuarterlyAdxThreshold();
    reasons.add(
        String.format(
            "ADX %.1f %s %.1f",
            current.adx(), passed ? ">" : "<=", config.getQuarterlyAdxThreshold()));
    return passed;
  }

  private static TrendDirection direction(
      Inputs inputs,
      boolean bullishEma,
      boolean bearishEma,
      boolean adxPassed,
      List<String> reasons) {
    IndicatorValues current = inputs.current();
    double fast = current.emaFast();
    double previousFast = inputs.previous().emaFast();
    reasons.add(String.format("close %.2f vs EMA5 %.2f", current.close(), fast));
    reasons.add(String.format("EMA5 %.2f vs previous EMA5 %.2f", fast, previousFast));
    boolean bullish = current.close() > fast && bullishEma && fast > previousFast;
    boolean bearish = current.close() < fast && bearishEma && fast < previousFast;
    if (adxPassed && bullish) {
      return TrendDirection.BULLISH;
    }
    if (adxPassed && bearish) {
      return TrendDirection.BEARISH;
    }
    return TrendDirection.SIDEWAYS;
  }

  private static TrendAssessment assessment(
      TimeFrame timeFrame,
      Inputs inputs,
      TrendDirection direction,
      boolean adxPassed,
      int slowPeriod,
      List<String> reasons) {
    IndicatorValues current = inputs.current();
    return new TrendAssessment(
        timeFrame,
        current.date(),
        true,
        direction,
        adxPassed,
        current.close(),
        current.emaFast(),
        inputs.previous().emaFast(),
        current.emaShort(),
        current.emaMedium(),
        current.emaLong(),
        current.adx(),
        slowPeriod,
        reasons);
  }

  private static Inputs inputs(
      TimeFrame timeFrame, List<StockOHLCV> completed, IndicatorSeries series) {
    String label = timeFrame.name().toLowerCase();
    if (completed == null || completed.size() < 2) {
      return Inputs.missing("need two completed " + label + " candles");
    }
    IndicatorValues current = series.at(completed.get(0).getDate());
    IndicatorValues previous = series.at(completed.get(1).getDate());
    if (current == null
        || previous == null
        || current.emaFast() == null
        || previous.emaFast() == null) {
      return Inputs.missing(label + " EMA5 needs more completed candles");
    }
    return new Inputs(current, previous, null);
  }

  private static boolean beyond(double value, double reference, boolean above) {
    return above ? value > reference : value < reference;
  }

  private record Inputs(IndicatorValues current, IndicatorValues previous, String missing) {
    static Inputs missing(String reason) {
      return new Inputs(null, null, reason);
    }
  }
}
