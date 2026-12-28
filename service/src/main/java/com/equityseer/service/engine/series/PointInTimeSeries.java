package com.equityseer.service.engine.series;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.type.TimeFrame;
import com.equityseer.util.CandleAggregator;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * One symbol's daily history with weekly, monthly, quarterly and yearly candles built from it.
 *
 * <p>A higher-timeframe candle counts as completed once {@code asOf} reaches the last calendar day
 * of its period (Sunday for weekly), so weekly decisions should be taken with a Sunday as-of date.
 * Callers only ever receive completed candles, which keeps historical evaluation free of look-ahead
 * even when the loaded history extends past {@code asOf}.
 */
public final class PointInTimeSeries {

  private final String symbol;
  private final List<StockOHLCV> daily;
  private final Map<TimeFrame, List<StockOHLCV>> periods = new EnumMap<>(TimeFrame.class);
  private final Map<TimeFrame, List<LocalDate>> periodEnds = new EnumMap<>(TimeFrame.class);
  private final Map<String, Object> cache = new HashMap<>();

  private PointInTimeSeries(String symbol, List<StockOHLCV> daily) {
    this.symbol = symbol;
    this.daily = daily;
  }

  public static PointInTimeSeries of(String symbol, List<StockOHLCV> dailyCandles) {
    List<StockOHLCV> chronological = new ArrayList<>();
    if (dailyCandles != null) {
      for (StockOHLCV candle : dailyCandles) {
        if (usable(candle)) {
          chronological.add(candle);
        }
      }
    }
    chronological.sort(Comparator.comparing(StockOHLCV::getDate));
    return new PointInTimeSeries(symbol, List.copyOf(chronological));
  }

  public String symbol() {
    return symbol;
  }

  public boolean isEmpty() {
    return daily.isEmpty();
  }

  public Optional<LocalDate> lastDate() {
    return daily.isEmpty() ? Optional.empty() : Optional.of(daily.getLast().getDate());
  }

  /** Daily candles in date order. */
  public List<StockOHLCV> dailyChronological() {
    return daily;
  }

  /** Completed candles on or before {@code asOf}, newest first. */
  public List<StockOHLCV> completed(TimeFrame timeFrame, LocalDate asOf) {
    return completed(timeFrame, asOf, Integer.MAX_VALUE);
  }

  /** Up to {@code maxCount} completed candles on or before {@code asOf}, newest first. */
  public List<StockOHLCV> completed(TimeFrame timeFrame, LocalDate asOf, int maxCount) {
    List<StockOHLCV> chronological = chronological(timeFrame);
    int end = completedCount(timeFrame, asOf);
    int start = Math.max(0, end - Math.max(0, maxCount));
    List<StockOHLCV> result = new ArrayList<>(chronological.subList(start, end));
    Collections.reverse(result);
    return result;
  }

  /**
   * Every candle of the timeframe, newest first, including the period still running at the end of
   * the loaded history. Only for indicator series whose value at a candle depends on that candle
   * and earlier ones; read such series at completed candle dates only.
   */
  public List<StockOHLCV> allCandlesNewestFirst(TimeFrame timeFrame) {
    List<StockOHLCV> result = new ArrayList<>(chronological(timeFrame));
    Collections.reverse(result);
    return result;
  }

  /** First daily session strictly after {@code date}, used for next-session entries and exits. */
  public Optional<StockOHLCV> firstSessionAfter(LocalDate date) {
    int index = upperBound(dailyDates(), date);
    return index < daily.size() ? Optional.of(daily.get(index)) : Optional.empty();
  }

  public Optional<StockOHLCV> sessionOn(LocalDate date) {
    int index = upperBound(dailyDates(), date) - 1;
    return index >= 0 && daily.get(index).getDate().equals(date)
        ? Optional.of(daily.get(index))
        : Optional.empty();
  }

  /** Memoises values derived from this series, such as full-history indicator series. */
  @SuppressWarnings("unchecked")
  public synchronized <T> T cached(String key, Supplier<T> supplier) {
    return (T) cache.computeIfAbsent(key, ignored -> supplier.get());
  }

  private int completedCount(TimeFrame timeFrame, LocalDate asOf) {
    return upperBound(ends(timeFrame), asOf);
  }

  private synchronized List<StockOHLCV> chronological(TimeFrame timeFrame) {
    return periods.computeIfAbsent(timeFrame, this::buildPeriods);
  }

  private List<StockOHLCV> buildPeriods(TimeFrame timeFrame) {
    if (timeFrame == TimeFrame.DAILY) {
      return daily;
    }
    List<StockOHLCV> newestFirst = CandleAggregator.aggregate(daily, timeFrame);
    List<StockOHLCV> chronological = new ArrayList<>(newestFirst);
    Collections.reverse(chronological);
    return List.copyOf(chronological);
  }

  private synchronized List<LocalDate> ends(TimeFrame timeFrame) {
    List<LocalDate> cached = periodEnds.get(timeFrame);
    if (cached != null) {
      return cached;
    }
    List<LocalDate> ends = new ArrayList<>();
    for (StockOHLCV candle : chronological(timeFrame)) {
      ends.add(CandleAggregator.periodEnd(candle.getDate(), timeFrame));
    }
    List<LocalDate> immutable = List.copyOf(ends);
    periodEnds.put(timeFrame, immutable);
    return immutable;
  }

  private List<LocalDate> dailyDates() {
    return ends(TimeFrame.DAILY);
  }

  /** Index of the first element strictly after {@code date}. */
  private static int upperBound(List<LocalDate> sortedDates, LocalDate date) {
    int low = 0;
    int high = sortedDates.size();
    while (low < high) {
      int mid = (low + high) >>> 1;
      if (sortedDates.get(mid).isAfter(date)) {
        high = mid;
      } else {
        low = mid + 1;
      }
    }
    return low;
  }

  private static boolean usable(StockOHLCV candle) {
    return candle != null
        && candle.getDate() != null
        && candle.getOpen() != null
        && candle.getHigh() != null
        && candle.getLow() != null
        && candle.getClose() != null
        && candle.getVolume() != null;
  }
}
