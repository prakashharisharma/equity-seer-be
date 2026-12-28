package com.equityseer.util;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.type.TimeFrame;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.experimental.UtilityClass;

/**
 * Builds higher-timeframe candles from daily candles. Candles are dated by period start: Monday for
 * weekly, the 1st for monthly, Jan/Apr/Jul/Oct 1st for quarterly and Jan 1st for yearly.
 */
@UtilityClass
public class CandleAggregator {

  /** Aggregates daily candles into the given timeframe, newest first. */
  public static List<StockOHLCV> aggregate(List<StockOHLCV> dailyData, TimeFrame timeFrame) {
    if (dailyData == null || dailyData.isEmpty() || timeFrame == null) {
      return List.of();
    }
    if (timeFrame == TimeFrame.DAILY) {
      return dailyData;
    }
    Map<LocalDate, List<StockOHLCV>> byPeriod =
        dailyData.stream()
            .collect(Collectors.groupingBy(ohlcv -> periodStart(ohlcv.getDate(), timeFrame)));
    return byPeriod.entrySet().stream()
        .sorted((e1, e2) -> e2.getKey().compareTo(e1.getKey()))
        .map(entry -> combine(entry.getValue(), entry.getKey()))
        .toList();
  }

  public static LocalDate periodStart(LocalDate date, TimeFrame timeFrame) {
    return switch (timeFrame) {
      case DAILY -> date;
      case WEEKLY -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
      case MONTHLY -> date.withDayOfMonth(1);
      case QUARTERLY -> quarterStart(date);
      case YEARLY -> LocalDate.of(date.getYear(), 1, 1);
    };
  }

  /** Last calendar day of the period that starts on {@code periodStart}. */
  public static LocalDate periodEnd(LocalDate periodStart, TimeFrame timeFrame) {
    return switch (timeFrame) {
      case DAILY -> periodStart;
      case WEEKLY -> periodStart.plusDays(6);
      case MONTHLY -> periodStart.withDayOfMonth(periodStart.lengthOfMonth());
      case QUARTERLY -> periodStart.plusMonths(3).minusDays(1);
      case YEARLY -> LocalDate.of(periodStart.getYear(), 12, 31);
    };
  }

  public static LocalDate quarterStart(LocalDate date) {
    int month = ((date.getMonthValue() - 1) / 3) * 3 + 1;
    return LocalDate.of(date.getYear(), month, 1);
  }

  static StockOHLCV combine(List<StockOHLCV> data, LocalDate periodDate) {
    if (data.isEmpty()) {
      return null;
    }
    List<StockOHLCV> sorted = new ArrayList<>(data);
    sorted.sort(Comparator.comparing(StockOHLCV::getDate));
    BigDecimal high =
        data.stream().map(StockOHLCV::getHigh).max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
    BigDecimal low =
        data.stream().map(StockOHLCV::getLow).min(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
    StockOHLCV aggregated = new StockOHLCV();
    aggregated.setSymbol(data.get(0).getSymbol());
    aggregated.setDate(periodDate);
    aggregated.setOpen(sorted.get(0).getOpen());
    aggregated.setHigh(high);
    aggregated.setLow(low);
    aggregated.setClose(sorted.get(sorted.size() - 1).getClose());
    aggregated.setVolume(data.stream().mapToLong(StockOHLCV::getVolume).sum());
    return aggregated;
  }
}
