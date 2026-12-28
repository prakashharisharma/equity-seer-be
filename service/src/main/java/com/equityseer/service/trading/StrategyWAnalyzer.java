package com.equityseer.service.trading;

import com.equityseer.config.MultiTimeframeStrategyConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.entity.trading.StrategyWMatch;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.service.technical.TechnicalAnalysisService;
import com.equityseer.type.StrategyWConfirmationType;
import com.equityseer.type.StrategyWStatus;
import com.equityseer.type.TimeFrame;
import com.equityseer.util.CompletedCandleSelector;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class StrategyWAnalyzer {

  static final double CLOSE_ABOVE_EMA5_RATIO = 1.012;
  static final double MIN_CONFIRMATION_CLOSE = 10.0;
  private static final int WEEKLY_FETCH_COUNT = 60;
  private static final int MONTHLY_FETCH_COUNT = 24;
  private static final int MIN_CANDLES = 3;
  private static final int MIN_EMA5_POINTS = 3;

  private final StockOHLCVService stockOHLCVService;
  private final TechnicalAnalysisService technicalAnalysisService;

  /**
   * Strategy W: weekly EMA5 slope reversal with a close reclaim, then confirmation when the signal
   * week or the next week closes above the previous month high. Confirmation also requires a close
   * of at least 10. The setup stays PENDING until the following week still closes above that same
   * previous month high. The original signal week is preserved when confirmation arrives later.
   *
   * <p>A signal that fails current-week confirmation stays PENDING until the next completed weekly
   * candle is available. If that candle fails next-week confirmation, or the hold week loses the
   * previous month high, the signal is EXPIRED.
   */
  public StrategyWMatch evaluate(
      String symbol, LocalDate signalDate, MultiTimeframeStrategyConfig config) {
    LocalDate latestEnd = CompletedCandleSelector.completedWeeklyEnd(signalDate);
    List<StockOHLCV> candles =
        stockOHLCVService.get(symbol, TimeFrame.WEEKLY, WEEKLY_FETCH_COUNT, latestEnd);
    if (!dated(candles, latestEnd.minusDays(6))) {
      return StrategyWMatch.insufficientData();
    }
    WeekSignal latest = weekSignal(symbol, candles, config);
    if (latest == null) {
      return StrategyWMatch.insufficientData();
    }
    StrategyWMatch carried = carryForward(symbol, candles, config, latest);
    if (carried != null) {
      return carried;
    }
    return toMatch(symbol, latest);
  }

  boolean ema5SlopeReversal(double ema5, double prevEma5, double prevPrevEma5) {
    return prevEma5 < prevPrevEma5 && ema5 > prevEma5;
  }

  boolean closeAboveEma5(double close, double ema5) {
    return ema5 > 0 && close >= ema5 * CLOSE_ABOVE_EMA5_RATIO;
  }

  boolean previousCloseBelowEma5(double prevClose, double prevEma5) {
    return prevClose < prevEma5;
  }

  boolean currentCloseAboveEma5(double close, double ema5) {
    return close > ema5;
  }

  boolean signal(
      boolean ema5SlopeReversal,
      boolean closeAboveEma5,
      boolean previousCloseBelowEma5,
      boolean currentCloseAboveEma5) {
    return ema5SlopeReversal && closeAboveEma5 && previousCloseBelowEma5 && currentCloseAboveEma5;
  }

  boolean closeAbovePrevMonthHigh(double close, Double prevMonthHigh) {
    return prevMonthHigh != null && prevMonthHigh > 0 && close > prevMonthHigh;
  }

  boolean confirmationCloseAllowed(double close) {
    return close >= MIN_CONFIRMATION_CLOSE;
  }

  boolean confirmsBreakout(double close, Double prevMonthHigh) {
    return confirmationCloseAllowed(close) && closeAbovePrevMonthHigh(close, prevMonthHigh);
  }

  public static boolean etfLike(String symbol, String name) {
    String normalizedSymbol = symbol == null ? "" : symbol.toUpperCase();
    String normalizedName = name == null ? "" : name.toUpperCase();
    return normalizedSymbol.contains("ETF")
        || normalizedSymbol.endsWith("BEES")
        || normalizedName.contains("ETF")
        || normalizedName.contains(" BEES")
        || normalizedName.contains("AMC -")
        || normalizedName.contains("AMC-");
  }

  StrategyWConfirmationType confirmationType(boolean closeAbovePrevMonthHigh) {
    if (closeAbovePrevMonthHigh) {
      return StrategyWConfirmationType.SIGNAL_WEEK_ABOVE_PREV_MONTH_HIGH;
    }
    return null;
  }

  private StrategyWMatch carryForward(
      String symbol,
      List<StockOHLCV> candles,
      MultiTimeframeStrategyConfig config,
      WeekSignal latest) {
    if (candles.size() <= MIN_CANDLES) {
      return null;
    }
    List<StockOHLCV> priorCandles = candles.subList(1, candles.size());
    if (!consecutive(candles.get(0), priorCandles.get(0))) {
      return null;
    }
    WeekSignal previous = weekSignal(symbol, priorCandles, config);
    if (previous == null) {
      return null;
    }
    Breakout breakout = confirmedBreakout(symbol, priorCandles, previous, config);
    if (breakout != null) {
      return holdOrExpire(symbol, breakout, latest, config);
    }
    if (!previous.signal || previous.confirmationType != null) {
      return null;
    }
    if (confirmsBreakout(latest.close, previousMonthHigh(symbol, latest.week, config))) {
      return pendingHold(
          symbol, previous, latest.week, StrategyWConfirmationType.NEXT_WEEK_ABOVE_PREV_MONTH_HIGH);
    }
    if (latest.signal) {
      return toMatch(symbol, latest);
    }
    return expired(symbol, previous, null);
  }

  private Breakout confirmedBreakout(
      String symbol,
      List<StockOHLCV> confirmationCandles,
      WeekSignal confirmation,
      MultiTimeframeStrategyConfig config) {
    WeekSignal priorSignal = priorUnconfirmedSignal(symbol, confirmationCandles, config);
    if (priorSignal != null
        && confirmsBreakout(
            confirmation.close, previousMonthHigh(symbol, confirmation.week, config))) {
      return new Breakout(
          priorSignal,
          confirmation.week,
          StrategyWConfirmationType.NEXT_WEEK_ABOVE_PREV_MONTH_HIGH);
    }
    if (confirmation.signal && confirmation.confirmationType != null) {
      return new Breakout(confirmation, confirmation.week, confirmation.confirmationType);
    }
    return null;
  }

  private WeekSignal priorUnconfirmedSignal(
      String symbol, List<StockOHLCV> confirmationCandles, MultiTimeframeStrategyConfig config) {
    if (confirmationCandles.size() <= MIN_CANDLES) {
      return null;
    }
    List<StockOHLCV> priorCandles = confirmationCandles.subList(1, confirmationCandles.size());
    if (!consecutive(confirmationCandles.get(0), priorCandles.get(0))) {
      return null;
    }
    WeekSignal prior = weekSignal(symbol, priorCandles, config);
    if (prior == null || !prior.signal || prior.confirmationType != null) {
      return null;
    }
    return prior;
  }

  private StrategyWMatch holdOrExpire(
      String symbol, Breakout breakout, WeekSignal latest, MultiTimeframeStrategyConfig config) {
    Double confirmationHigh = previousMonthHigh(symbol, breakout.confirmationWeek, config);
    if (closeAbovePrevMonthHigh(latest.close, confirmationHigh)) {
      return confirmedHold(symbol, breakout);
    }
    return expired(symbol, breakout.signal, breakout.confirmationWeek);
  }

  private WeekSignal weekSignal(
      String symbol, List<StockOHLCV> candles, MultiTimeframeStrategyConfig config) {
    if (candles == null || candles.size() < MIN_CANDLES || !priced(candles, MIN_CANDLES)) {
      return null;
    }
    List<TechnicalIndicator<Double>> ema5 =
        technicalAnalysisService.calculateEMA(symbol, candles, config.getEma5Period());
    if (!ready(ema5, MIN_EMA5_POINTS)) {
      return null;
    }
    return buildSignal(symbol, candles, ema5, config);
  }

  private WeekSignal buildSignal(
      String symbol,
      List<StockOHLCV> candles,
      List<TechnicalIndicator<Double>> ema5,
      MultiTimeframeStrategyConfig config) {
    StockOHLCV current = candles.get(0);
    StockOHLCV previous = candles.get(1);
    double close = value(current.getClose());
    double prevClose = value(previous.getClose());
    double curEma5 = emaValue(ema5, 0);
    double prevEma5 = emaValue(ema5, 1);
    double prevPrevEma5 = emaValue(ema5, 2);
    boolean slope = ema5SlopeReversal(curEma5, prevEma5, prevPrevEma5);
    boolean closeAbove = closeAboveEma5(close, curEma5);
    boolean prevBelow = previousCloseBelowEma5(prevClose, prevEma5);
    boolean closeAboveNow = currentCloseAboveEma5(close, curEma5);
    boolean signaled = signal(slope, closeAbove, prevBelow, closeAboveNow);
    StrategyWConfirmationType type = null;
    if (signaled) {
      type =
          confirmationType(
              confirmsBreakout(close, previousMonthHigh(symbol, current.getDate(), config)));
    }
    return new WeekSignal(
        current.getDate(), close, slope, closeAbove, prevBelow, closeAboveNow, signaled, type);
  }

  private Double previousMonthHigh(
      String symbol, LocalDate weekMonday, MultiTimeframeStrategyConfig config) {
    LocalDate prevMonthEnd = previousMonthEnd(weekMonday);
    int fetchCount =
        config != null && config.getMonthlyFetchCount() > 0
            ? config.getMonthlyFetchCount()
            : MONTHLY_FETCH_COUNT;
    List<StockOHLCV> monthlyCandles =
        stockOHLCVService.get(symbol, TimeFrame.MONTHLY, fetchCount, prevMonthEnd);
    if (monthlyCandles == null
        || monthlyCandles.isEmpty()
        || monthlyCandles.getFirst().getHigh() == null
        || !prevMonthEnd.withDayOfMonth(1).equals(monthlyCandles.getFirst().getDate())) {
      return null;
    }
    return value(monthlyCandles.getFirst().getHigh());
  }

  static LocalDate previousMonthEnd(LocalDate weekMonday) {
    return weekMonday.plusDays(6).withDayOfMonth(1).minusDays(1);
  }

  private StrategyWMatch toMatch(String symbol, WeekSignal week) {
    StrategyWStatus status = status(week);
    LocalDate confirmationWeek = week.signal && week.confirmationType != null ? week.week : null;
    return StrategyWMatch.builder()
        .strategyName(StrategyWMatch.STRATEGY_NAME)
        .symbol(symbol)
        .signal(week.signal)
        .ema5SlopeReversal(week.ema5SlopeReversal)
        .closeAboveEma5(week.closeAboveEma5)
        .previousCloseBelowEma5(week.previousCloseBelowEma5)
        .currentCloseAboveEma5(week.currentCloseAboveEma5)
        .confirmationType(week.signal ? week.confirmationType : null)
        .signalWeek(week.signal ? week.week : null)
        .confirmationWeek(confirmationWeek)
        .finalStatus(status)
        .matched(false)
        .hasSufficientData(true)
        .build();
  }

  private static StrategyWStatus status(WeekSignal week) {
    if (!week.signal) {
      return null;
    }
    return StrategyWStatus.PENDING;
  }

  private static StrategyWMatch pendingHold(
      String symbol,
      WeekSignal signal,
      LocalDate confirmationWeek,
      StrategyWConfirmationType confirmationType) {
    return StrategyWMatch.builder()
        .strategyName(StrategyWMatch.STRATEGY_NAME)
        .symbol(symbol)
        .signal(true)
        .ema5SlopeReversal(signal.ema5SlopeReversal)
        .closeAboveEma5(signal.closeAboveEma5)
        .previousCloseBelowEma5(signal.previousCloseBelowEma5)
        .currentCloseAboveEma5(signal.currentCloseAboveEma5)
        .confirmationType(confirmationType)
        .signalWeek(signal.week)
        .confirmationWeek(confirmationWeek)
        .finalStatus(StrategyWStatus.PENDING)
        .matched(false)
        .hasSufficientData(true)
        .build();
  }

  private static StrategyWMatch confirmedHold(String symbol, Breakout breakout) {
    return StrategyWMatch.builder()
        .strategyName(StrategyWMatch.STRATEGY_NAME)
        .symbol(symbol)
        .signal(true)
        .ema5SlopeReversal(breakout.signal.ema5SlopeReversal)
        .closeAboveEma5(breakout.signal.closeAboveEma5)
        .previousCloseBelowEma5(breakout.signal.previousCloseBelowEma5)
        .currentCloseAboveEma5(breakout.signal.currentCloseAboveEma5)
        .confirmationType(breakout.confirmationType)
        .signalWeek(breakout.signal.week)
        .confirmationWeek(breakout.confirmationWeek)
        .finalStatus(StrategyWStatus.CONFIRMED)
        .matched(true)
        .hasSufficientData(true)
        .build();
  }

  private static StrategyWMatch expired(
      String symbol, WeekSignal previous, LocalDate confirmationWeek) {
    return StrategyWMatch.builder()
        .strategyName(StrategyWMatch.STRATEGY_NAME)
        .symbol(symbol)
        .signal(true)
        .ema5SlopeReversal(previous.ema5SlopeReversal)
        .closeAboveEma5(previous.closeAboveEma5)
        .previousCloseBelowEma5(previous.previousCloseBelowEma5)
        .currentCloseAboveEma5(previous.currentCloseAboveEma5)
        .signalWeek(previous.week)
        .confirmationWeek(confirmationWeek)
        .finalStatus(StrategyWStatus.EXPIRED)
        .matched(false)
        .hasSufficientData(true)
        .build();
  }

  private static boolean dated(List<StockOHLCV> candles, LocalDate expectedMonday) {
    return candles != null
        && candles.size() >= MIN_CANDLES
        && expectedMonday.equals(candles.getFirst().getDate());
  }

  private static boolean consecutive(StockOHLCV latest, StockOHLCV previous) {
    return latest.getDate() != null
        && previous.getDate() != null
        && latest.getDate().equals(previous.getDate().plusWeeks(1));
  }

  private static boolean priced(List<StockOHLCV> candles, int count) {
    for (int i = 0; i < count; i++) {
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

  private static boolean ready(List<TechnicalIndicator<Double>> values, int minimum) {
    return values != null && values.size() >= minimum;
  }

  private static double value(BigDecimal number) {
    return number.doubleValue();
  }

  private static double emaValue(List<TechnicalIndicator<Double>> values, int index) {
    Double value = values.get(index).getValue();
    return value != null ? value : 0.0;
  }

  record WeekSignal(
      LocalDate week,
      double close,
      boolean ema5SlopeReversal,
      boolean closeAboveEma5,
      boolean previousCloseBelowEma5,
      boolean currentCloseAboveEma5,
      boolean signal,
      StrategyWConfirmationType confirmationType) {}

  record Breakout(
      WeekSignal signal, LocalDate confirmationWeek, StrategyWConfirmationType confirmationType) {}
}
