package com.equityseer.service.trading;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.entity.trading.StrategySMatch;
import com.equityseer.modal.SupportFilterResult;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.service.technical.SupportAnalyzer;
import com.equityseer.service.technical.TechnicalAnalysisService;
import com.equityseer.type.TimeFrame;
import com.equityseer.util.CompletedCandleSelector;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class StrategySAnalyzer {

  private static final int WEEKLY_FETCH_COUNT = 36;
  private static final int MONTHLY_POST_FETCH_COUNT = 24;
  private static final int EMA_PERIOD = 5;

  private final StockOHLCVService stockOHLCVService;
  private final TechnicalAnalysisService technicalAnalysisService;
  private final SupportAnalyzer supportAnalyzer;
  private final StrategySMonthlyPostFilter monthlyPostFilter;
  private final MonthlyVolumeFilter monthlyVolumeFilter;

  /**
   * Strategy S: monthly volume SMA 10 is above 10 lakh, quarterly horizontal support is valid as of
   * the last completed quarter, the latest completed week is green, and at least one weekly trigger
   * is true. A weekly match must also pass the current-month post-filter.
   */
  public StrategySMatch evaluate(String symbol, LocalDate asOf) {
    LocalDate weekEnd = CompletedCandleSelector.completedWeeklyEnd(asOf);
    LocalDate monthStart = CompletedCandleSelector.completedMonthlyEnd(weekEnd).withDayOfMonth(1);
    Long volumeSma = monthlyVolumeFilter.volumeSma10(symbol, weekEnd);
    if (volumeSma == null) {
      return StrategySMatch.insufficientData();
    }
    if (!MonthlyVolumeFilter.passed(volumeSma)) {
      return volumeRejected(symbol, monthStart, volumeSma);
    }
    List<StockOHLCV> weekly =
        stockOHLCVService.get(symbol, TimeFrame.WEEKLY, WEEKLY_FETCH_COUNT, weekEnd);
    if (!weeklyReady(weekly, weekEnd.minusDays(6))) {
      return StrategySMatch.insufficientData();
    }
    List<TechnicalIndicator<Double>> ema5 =
        technicalAnalysisService.calculateEMA(symbol, weekly, EMA_PERIOD);
    if (ema5 == null || ema5.size() < 3) {
      return StrategySMatch.insufficientData();
    }
    SupportFilterResult support =
        supportAnalyzer.horizontalSupport(symbol, TimeFrame.QUARTERLY, weekEnd);
    StrategySMatch weeklyMatch = match(symbol, weekly, monthStart, ema5, volumeSma, support);
    if (!weeklyMatch.isMatched()) {
      return weeklyMatch;
    }
    return applyMonthlyPostFilter(symbol, weekEnd, weeklyMatch);
  }

  private StrategySMatch applyMonthlyPostFilter(
      String symbol, LocalDate weekEnd, StrategySMatch weeklyMatch) {
    List<StockOHLCV> currentMonthly =
        stockOHLCVService.get(symbol, TimeFrame.MONTHLY, MONTHLY_POST_FETCH_COUNT, weekEnd);
    StrategySMonthlyPostFilter.Result post =
        monthlyPostFilter.evaluate(symbol, currentMonthly, weekEnd.withDayOfMonth(1));
    weeklyMatch.setMonthlyPostFilterPassed(post.passed());
    weeklyMatch.setMatched(post.passed());
    return weeklyMatch;
  }

  public boolean passesMonthlyVolume(String symbol, LocalDate asOf) {
    return monthlyVolumeFilter.passes(symbol, CompletedCandleSelector.completedWeeklyEnd(asOf));
  }

  private StrategySMatch match(
      String symbol,
      List<StockOHLCV> weekly,
      LocalDate month,
      List<TechnicalIndicator<Double>> ema5,
      long volumeSma,
      SupportFilterResult support) {
    StockOHLCV current = weekly.get(0);
    StockOHLCV previous = weekly.get(1);
    boolean volumePassed = MonthlyVolumeFilter.passed(volumeSma);
    boolean green = current.getClose().doubleValue() > current.getOpen().doubleValue();
    boolean reclaim =
        ema5Reclaim(
            previous.getClose().doubleValue(),
            value(ema5, 1),
            current.getClose().doubleValue(),
            value(ema5, 0));
    boolean slope = ema5SlopeChange(value(ema5, 0), value(ema5, 1), value(ema5, 2));
    boolean breakout =
        closeAbovePrevWeekHigh(current.getClose().doubleValue(), previous.getHigh().doubleValue());
    boolean supportPassed = support != null && support.valid();
    boolean matched = volumePassed && supportPassed && green && (reclaim || slope || breakout);
    return StrategySMatch.builder()
        .strategyName(StrategySMatch.STRATEGY_NAME)
        .symbol(symbol)
        .week(current.getDate())
        .month(month)
        .monthlyVolatilityPassed(volumePassed)
        .weeklyGreen(green)
        .ema5Reclaim(reclaim)
        .ema5SlopeChange(slope)
        .closeAbovePrevWeekHigh(breakout)
        .horizontalSupportPassed(supportPassed)
        .horizontalSupport(support == null ? 0.0 : support.support())
        .horizontalSupportRespects(support == null ? 0 : support.respectCount())
        .monthlyVolumeSma10(volumeSma)
        .matched(matched)
        .hasSufficientData(true)
        .build();
  }

  private static StrategySMatch volumeRejected(String symbol, LocalDate month, long volumeSma) {
    return StrategySMatch.builder()
        .strategyName(StrategySMatch.STRATEGY_NAME)
        .symbol(symbol)
        .month(month)
        .monthlyVolatilityPassed(false)
        .monthlyVolumeSma10(volumeSma)
        .matched(false)
        .hasSufficientData(true)
        .build();
  }

  static boolean ema5Reclaim(double prevClose, double prevEma5, double close, double ema5) {
    return prevClose < prevEma5 && close > ema5;
  }

  static boolean ema5SlopeChange(double ema5, double prevEma5, double prevPrevEma5) {
    return prevEma5 < prevPrevEma5 && ema5 > prevEma5;
  }

  static boolean closeAbovePrevWeekHigh(double close, double prevHigh) {
    return close > prevHigh;
  }

  private static boolean weeklyReady(List<StockOHLCV> weekly, LocalDate weekMonday) {
    return weekly != null
        && weekly.size() >= 3
        && weekMonday.equals(weekly.get(0).getDate())
        && priced(weekly.get(0))
        && priced(weekly.get(1));
  }

  private static boolean priced(StockOHLCV candle) {
    return candle.getOpen() != null
        && candle.getHigh() != null
        && candle.getLow() != null
        && candle.getClose() != null;
  }

  private static double value(List<TechnicalIndicator<Double>> ema5, int index) {
    Double value = ema5.get(index).getValue();
    return value == null ? 0.0 : value;
  }
}
