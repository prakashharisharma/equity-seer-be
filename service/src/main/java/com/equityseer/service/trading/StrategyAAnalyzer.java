package com.equityseer.service.trading;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.entity.trading.StrategyAMatch;
import com.equityseer.modal.SupportFilterResult;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.service.technical.SupportAnalyzer;
import com.equityseer.service.technical.TechnicalAnalysisService;
import com.equityseer.type.MovingAverage;
import com.equityseer.type.StrategyAConfirmationType;
import com.equityseer.type.TimeFrame;
import com.equityseer.util.CompletedCandleSelector;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Strategy A on DAILY, WEEKLY, MONTHLY, or QUARTERLY candles. The current candle is the candle of
 * that timeframe containing the as-of date: the trading day itself, the Monday-dated week, the
 * month, or the calendar quarter. A daily as-of date without a trading candle has insufficient
 * data.
 *
 * <p>Level 0: monthly volume SMA 10 on the last completed month is above 10 lakh, whatever the
 * timeframe. Level 1: current candle gain versus previous close is below the timeframe cap (DAILY
 * 2%, WEEKLY 6%, MONTHLY 18%, QUARTERLY 54%), and the candle is green with a close above EMA5, or
 * green with a higher high and higher low, or red with a higher high, higher low, low at or below
 * EMA5, and close above EMA5. Level 2: current or previous candle volume is above its volume SMA10.
 * Level 3: previous candle reclaimed EMA5, or EMA5 turned up on the previous candle after falling.
 * Level 4: quarterly horizontal support is valid as of the last completed quarter, or EMA20, EMA50,
 * SMA100, or SMA200 support is valid on candles ending at the current, previous, or second previous
 * candle.
 */
@Service
@RequiredArgsConstructor
public class StrategyAAnalyzer {

  static final int EMA_PERIOD = 5;
  static final int VOLUME_SMA_PERIOD = 10;
  static final String HORIZONTAL = "HORIZONTAL";
  static final int SUPPORT_CANDLES = 3;
  private static final int SIGNAL_FETCH_COUNT = 24;

  private final StockOHLCVService stockOHLCVService;
  private final TechnicalAnalysisService technicalAnalysisService;
  private final SupportAnalyzer supportAnalyzer;
  private final MonthlyVolumeFilter monthlyVolumeFilter;

  public StrategyAMatch evaluate(String symbol, LocalDate asOf, TimeFrame timeFrame) {
    double maxGain = maxGainPct(timeFrame);
    Long monthlyVolumeSma = monthlyVolumeFilter.volumeSma10(symbol, asOf);
    if (monthlyVolumeSma == null) {
      return StrategyAMatch.insufficientData();
    }
    if (!MonthlyVolumeFilter.passed(monthlyVolumeSma)) {
      return volumeRejected(symbol, asOf, timeFrame, monthlyVolumeSma);
    }
    List<StockOHLCV> candles = stockOHLCVService.get(symbol, timeFrame, SIGNAL_FETCH_COUNT, asOf);
    if (!ready(candles, candleStart(asOf, timeFrame))) {
      return StrategyAMatch.insufficientData();
    }
    Map<LocalDate, Double> ema5 =
        byDate(technicalAnalysisService.calculateEMA(symbol, candles, EMA_PERIOD));
    Map<LocalDate, Long> volumeSma =
        volumeByDate(
            technicalAnalysisService.calculateVolumeSMA(symbol, candles, VOLUME_SMA_PERIOD));
    double[] ema = new double[4];
    for (int i = 0; i < ema.length; i++) {
      Double value = ema5.get(candles.get(i).getDate());
      if (value == null) {
        return StrategyAMatch.insufficientData();
      }
      ema[i] = value;
    }
    StrategyAMatch match = signals(symbol, candles, ema, volumeSma, maxGain);
    match.setTimeFrame(timeFrame);
    match.setMonthlyVolumeSma10(monthlyVolumeSma);
    match.setMonthlyVolumePassed(true);
    if (!match.isMatched()) {
      return match;
    }
    return applySupport(symbol, asOf, timeFrame, match);
  }

  private static StrategyAMatch volumeRejected(
      String symbol, LocalDate asOf, TimeFrame timeFrame, long volumeSma) {
    return StrategyAMatch.builder()
        .strategyName(StrategyAMatch.STRATEGY_NAME)
        .symbol(symbol)
        .timeFrame(timeFrame)
        .candleDate(candleStart(asOf, timeFrame))
        .supports(List.of())
        .monthlyVolumeSma10(volumeSma)
        .monthlyVolumePassed(false)
        .matched(false)
        .hasSufficientData(true)
        .build();
  }

  private StrategyAMatch signals(
      String symbol,
      List<StockOHLCV> candles,
      double[] ema,
      Map<LocalDate, Long> volumeSma,
      double maxGain) {
    StockOHLCV current = candles.get(0);
    StockOHLCV previous = candles.get(1);
    StockOHLCV prevPrev = candles.get(2);
    double gain = gainPct(closeOf(current), closeOf(previous));
    StrategyAConfirmationType confirmation = confirmation(current, previous, ema[0]);
    boolean currentVolume = volumeAbove(current, volumeSma);
    boolean prevVolume = volumeAbove(previous, volumeSma);
    boolean reclaim =
        StrategySAnalyzer.ema5Reclaim(closeOf(prevPrev), ema[2], closeOf(previous), ema[1]);
    boolean slope = StrategySAnalyzer.ema5SlopeChange(ema[1], ema[2], ema[3]);
    boolean matched =
        gain < maxGain
            && confirmation != null
            && (currentVolume || prevVolume)
            && (reclaim || slope);
    return StrategyAMatch.builder()
        .strategyName(StrategyAMatch.STRATEGY_NAME)
        .symbol(symbol)
        .candleDate(current.getDate())
        .close(closeOf(current))
        .gainPct(gain)
        .confirmation(confirmation)
        .currentVolumeAboveSma10(currentVolume)
        .prevVolumeAboveSma10(prevVolume)
        .prevEma5Reclaim(reclaim)
        .prevEma5SlopeChange(slope)
        .supports(List.of())
        .matched(matched)
        .hasSufficientData(true)
        .build();
  }

  private StrategyAMatch applySupport(
      String symbol, LocalDate asOf, TimeFrame timeFrame, StrategyAMatch match) {
    List<String> supports = new ArrayList<>();
    SupportFilterResult primary = null;
    SupportFilterResult horizontal =
        supportAnalyzer.horizontalSupport(symbol, TimeFrame.QUARTERLY, asOf);
    if (horizontal.valid()) {
      supports.add(HORIZONTAL + "@" + CompletedCandleSelector.completedQuarterlyEnd(asOf, false));
      primary = horizontal;
    }
    List<StockOHLCV> candles =
        stockOHLCVService.get(symbol, timeFrame, SupportAnalyzer.MA_FETCH_COUNT, asOf);
    for (int offset = 0; offset < SUPPORT_CANDLES && offset + 2 <= candles.size(); offset++) {
      List<StockOHLCV> window = candles.subList(offset, candles.size());
      String candleDate = window.get(0).getDate().toString();
      for (MovingAverage ma : MovingAverage.values()) {
        SupportFilterResult result = supportAnalyzer.maSupport(symbol, window, ma);
        if (result.valid()) {
          supports.add(ma + "@" + candleDate);
          primary = primary == null ? result : primary;
        }
      }
    }
    match.setSupports(supports);
    if (primary != null) {
      match.setSupportPrice(primary.support());
      match.setSupportRespects(primary.respectCount());
    }
    match.setMatched(primary != null);
    return match;
  }

  static double maxGainPct(TimeFrame timeFrame) {
    if (timeFrame == null) {
      throw unsupported(null);
    }
    return switch (timeFrame) {
      case DAILY -> 2.0;
      case WEEKLY -> 6.0;
      case MONTHLY -> 18.0;
      case QUARTERLY -> 54.0;
      case YEARLY -> throw unsupported(timeFrame);
    };
  }

  /** Date of the candle containing {@code asOf}, matching how StockOHLCVService dates candles. */
  static LocalDate candleStart(LocalDate asOf, TimeFrame timeFrame) {
    return switch (timeFrame) {
      case DAILY -> asOf;
      case WEEKLY -> asOf.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
      case MONTHLY -> asOf.withDayOfMonth(1);
      case QUARTERLY -> LocalDate.of(asOf.getYear(), (asOf.getMonthValue() - 1) / 3 * 3 + 1, 1);
      case YEARLY -> throw unsupported(timeFrame);
    };
  }

  private static IllegalArgumentException unsupported(TimeFrame timeFrame) {
    return new IllegalArgumentException(
        "Strategy A supports DAILY, WEEKLY, MONTHLY, QUARTERLY; got " + timeFrame);
  }

  static double gainPct(double close, double prevClose) {
    if (prevClose <= 0) {
      return Double.POSITIVE_INFINITY;
    }
    return (close - prevClose) / prevClose * 100.0;
  }

  static StrategyAConfirmationType confirmation(
      StockOHLCV current, StockOHLCV previous, double ema5) {
    double close = closeOf(current);
    double open = current.getOpen().doubleValue();
    double low = current.getLow().doubleValue();
    boolean higherHighLow =
        current.getHigh().doubleValue() > previous.getHigh().doubleValue()
            && low > previous.getLow().doubleValue();
    if (close > open && close > ema5) {
      return StrategyAConfirmationType.GREEN_CLOSE_ABOVE_EMA5;
    }
    if (close > open && higherHighLow) {
      return StrategyAConfirmationType.GREEN_HIGHER_HIGH_HIGHER_LOW;
    }
    if (close < open && higherHighLow && low <= ema5 && close > ema5) {
      return StrategyAConfirmationType.RED_HIGHER_HIGH_HIGHER_LOW_EMA5_REJECTION;
    }
    return null;
  }

  static boolean volumeAbove(StockOHLCV candle, Map<LocalDate, Long> volumeSma) {
    Long sma = volumeSma.get(candle.getDate());
    return candle.getVolume() != null && sma != null && candle.getVolume() > sma;
  }

  private static boolean ready(List<StockOHLCV> candles, LocalDate currentStart) {
    if (candles == null
        || candles.size() <= VOLUME_SMA_PERIOD
        || !currentStart.equals(candles.get(0).getDate())) {
      return false;
    }
    for (int i = 0; i < 3; i++) {
      StockOHLCV candle = candles.get(i);
      if (candle.getOpen() == null
          || candle.getHigh() == null
          || candle.getLow() == null
          || candle.getClose() == null) {
        return false;
      }
    }
    return true;
  }

  private static Map<LocalDate, Double> byDate(List<TechnicalIndicator<Double>> points) {
    Map<LocalDate, Double> values = new HashMap<>();
    if (points == null) {
      return values;
    }
    for (TechnicalIndicator<Double> point : points) {
      if (point.getDate() != null && point.getValue() != null) {
        values.put(LocalDate.parse(point.getDate()), point.getValue());
      }
    }
    return values;
  }

  private static Map<LocalDate, Long> volumeByDate(List<TechnicalIndicator<Long>> points) {
    Map<LocalDate, Long> values = new HashMap<>();
    if (points == null) {
      return values;
    }
    for (TechnicalIndicator<Long> point : points) {
      if (point.getDate() != null && point.getValue() != null) {
        values.put(LocalDate.parse(point.getDate()), point.getValue());
      }
    }
    return values;
  }

  private static double closeOf(StockOHLCV candle) {
    return candle.getClose().doubleValue();
  }
}
