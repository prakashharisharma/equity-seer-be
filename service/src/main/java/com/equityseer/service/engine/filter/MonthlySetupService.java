package com.equityseer.service.engine.filter;

import com.equityseer.config.engine.MonthlySetupConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.IndicatorValues;
import com.equityseer.modal.engine.MonthlySetup;
import com.equityseer.service.engine.indicator.IndicatorSeries;
import com.equityseer.type.TimeFrame;
import com.equityseer.type.engine.SetupStatus;
import com.equityseer.type.engine.TrendDirection;
import com.equityseer.util.CandleAggregator;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Monthly Strategy B Combined. Bullish: previous month red, current month green, close above EMA5,
 * EMA5 slope turning from down to up, |EMA5 - EMA20| / close at least 1% and an upper wick under
 * 20% of the body. Bearish mirrors each condition and is used for classification only.
 *
 * <p>A setup is usable from the first weekly close on or after the month end and expires after the
 * configured number of weekly closes, or earlier when a weekly close falls below the setup low.
 */
@Service
public class MonthlySetupService {

  private static final int MONTHS_TO_CHECK = 2;

  /** Evaluates the newest candle of {@code completedMonthly} (newest first). */
  public MonthlySetup evaluate(
      List<StockOHLCV> completedMonthly, IndicatorSeries series, MonthlySetupConfig config) {
    if (completedMonthly == null || completedMonthly.size() < 3) {
      return none(completedMonthly, config, "need three completed monthly candles");
    }
    StockOHLCV current = completedMonthly.get(0);
    StockOHLCV previous = completedMonthly.get(1);
    IndicatorValues now = series.at(current.getDate());
    IndicatorValues before = series.at(previous.getDate());
    IndicatorValues beforeThat = series.at(completedMonthly.get(2).getDate());
    if (now == null
        || before == null
        || beforeThat == null
        || now.emaFast() == null
        || before.emaFast() == null
        || beforeThat.emaFast() == null
        || now.emaMedium() == null) {
      return none(completedMonthly, config, "monthly EMA5/EMA20 need more completed months");
    }
    List<String> reasons = new ArrayList<>();
    TrendDirection direction = direction(now, before, beforeThat, config, reasons);
    return build(current, now, before, beforeThat, direction, config, reasons);
  }

  /** Most recent bullish setup among the last completed months whose usable window covers asOf. */
  public Optional<MonthlySetup> latestBullishSetup(
      List<StockOHLCV> completedMonthly,
      IndicatorSeries series,
      MonthlySetupConfig config,
      LocalDate asOf) {
    for (int offset = 0; offset < MONTHS_TO_CHECK && offset < completedMonthly.size(); offset++) {
      MonthlySetup setup =
          evaluate(completedMonthly.subList(offset, completedMonthly.size()), series, config);
      if (setup.bullish() && !asOf.isAfter(setup.expiryWeekEnd())) {
        return Optional.of(setup);
      }
    }
    return Optional.empty();
  }

  /** Status of a bullish setup at the weekly close {@code asOf}. */
  public SetupStatus status(
      MonthlySetup setup,
      List<StockOHLCV> completedWeekly,
      LocalDate asOf,
      MonthlySetupConfig config) {
    if (asOf.isBefore(setup.firstActiveWeekEnd())) {
      return SetupStatus.PENDING;
    }
    if (asOf.isAfter(setup.expiryWeekEnd())) {
      return SetupStatus.EXPIRED;
    }
    if (config.isInvalidateOnSetupLowBreak()) {
      for (StockOHLCV week : completedWeekly) {
        LocalDate weekEnd = CandleAggregator.periodEnd(week.getDate(), TimeFrame.WEEKLY);
        if (weekEnd.isBefore(setup.firstActiveWeekEnd())) {
          break;
        }
        if (!weekEnd.isAfter(asOf) && week.getClose().doubleValue() < setup.low()) {
          return SetupStatus.INVALIDATED;
        }
      }
    }
    return SetupStatus.ACTIVE;
  }

  public static double emaSeparationPct(double emaFast, double emaMedium, double close) {
    return close == 0 ? 0.0 : Math.abs(emaFast - emaMedium) / close * 100.0;
  }

  public static boolean slopeTurnsUp(double beforeThat, double before, double now) {
    return before < beforeThat && now > before;
  }

  public static boolean slopeTurnsDown(double beforeThat, double before, double now) {
    return before > beforeThat && now < before;
  }

  /** Body &gt; 0 and the wick on the candle's direction side is under {@code ratio} of the body. */
  public static boolean strongCandle(
      double open, double high, double low, double close, double ratio, boolean bullish) {
    double body = Math.abs(close - open);
    double wick = bullish ? high - Math.max(open, close) : Math.min(open, close) - low;
    return body > 0 && wick < body * ratio;
  }

  private static TrendDirection direction(
      IndicatorValues now,
      IndicatorValues before,
      IndicatorValues beforeThat,
      MonthlySetupConfig config,
      List<String> reasons) {
    double separation = emaSeparationPct(now.emaFast(), now.emaMedium(), now.close());
    boolean separated = separation >= config.getMinEmaSeparationPct();
    boolean bullish =
        before.bearishCandle()
            && now.bullishCandle()
            && now.close() > now.emaFast()
            && slopeTurnsUp(beforeThat.emaFast(), before.emaFast(), now.emaFast())
            && separated
            && strongCandle(
                now.open(),
                now.high(),
                now.low(),
                now.close(),
                config.getMaxWickToBodyRatio(),
                true);
    boolean bearish =
        before.bullishCandle()
            && now.bearishCandle()
            && now.close() < now.emaFast()
            && slopeTurnsDown(beforeThat.emaFast(), before.emaFast(), now.emaFast())
            && separated
            && strongCandle(
                now.open(),
                now.high(),
                now.low(),
                now.close(),
                config.getMaxWickToBodyRatio(),
                false);
    reasons.add(String.format("previous %s, current %s", colour(before), colour(now)));
    reasons.add(String.format("close %.2f vs EMA5 %.2f", now.close(), now.emaFast()));
    reasons.add(
        String.format(
            "EMA5 %.2f -> %.2f -> %.2f", beforeThat.emaFast(), before.emaFast(), now.emaFast()));
    reasons.add(String.format("EMA5/EMA20 separation %.2f%%", separation));
    if (bullish) {
      return TrendDirection.BULLISH;
    }
    return bearish ? TrendDirection.BEARISH : TrendDirection.SIDEWAYS;
  }

  private static MonthlySetup build(
      StockOHLCV current,
      IndicatorValues now,
      IndicatorValues before,
      IndicatorValues beforeThat,
      TrendDirection direction,
      MonthlySetupConfig config,
      List<String> reasons) {
    LocalDate monthEnd = CandleAggregator.periodEnd(current.getDate(), TimeFrame.MONTHLY);
    LocalDate firstActive = firstActiveWeekEnd(monthEnd);
    return new MonthlySetup(
        current.getDate(),
        monthEnd,
        direction,
        now.open(),
        now.high(),
        now.low(),
        now.close(),
        now.emaFast(),
        before.emaFast(),
        beforeThat.emaFast(),
        now.emaMedium(),
        emaSeparationPct(now.emaFast(), now.emaMedium(), now.close()),
        wickToBody(now, direction != TrendDirection.BEARISH),
        firstActive,
        firstActive.plusWeeks(Math.max(1, config.getExpiryWeeks()) - 1L),
        reasons);
  }

  private static MonthlySetup none(
      List<StockOHLCV> completedMonthly, MonthlySetupConfig config, String reason) {
    StockOHLCV current =
        completedMonthly == null || completedMonthly.isEmpty() ? null : completedMonthly.get(0);
    LocalDate monthDate = current == null ? null : current.getDate();
    LocalDate monthEnd =
        monthDate == null ? null : CandleAggregator.periodEnd(monthDate, TimeFrame.MONTHLY);
    LocalDate firstActive = monthEnd == null ? null : firstActiveWeekEnd(monthEnd);
    LocalDate expiry =
        firstActive == null
            ? null
            : firstActive.plusWeeks(Math.max(1, config.getExpiryWeeks()) - 1L);
    return new MonthlySetup(
        monthDate,
        monthEnd,
        TrendDirection.SIDEWAYS,
        0,
        0,
        0,
        0,
        null,
        null,
        null,
        null,
        0,
        0,
        firstActive,
        expiry,
        List.of(reason));
  }

  /** First Sunday on or after the month end: the first weekly close that knows the full month. */
  static LocalDate firstActiveWeekEnd(LocalDate monthEnd) {
    return monthEnd.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
  }

  private static double wickToBody(IndicatorValues candle, boolean upperWick) {
    double body = Math.abs(candle.close() - candle.open());
    double wick =
        upperWick
            ? candle.high() - Math.max(candle.open(), candle.close())
            : Math.min(candle.open(), candle.close()) - candle.low();
    return body == 0 ? Double.POSITIVE_INFINITY : wick / body;
  }

  private static String colour(IndicatorValues candle) {
    if (candle.bullishCandle()) {
      return "green";
    }
    return candle.bearishCandle() ? "red" : "doji";
  }
}
