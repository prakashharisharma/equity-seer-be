package com.equityseer.util;

import com.equityseer.type.TimeFrame;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import lombok.experimental.UtilityClass;

/**
 * Selects as-of dates for completed higher-timeframe candles so historical evaluation does not use
 * running quarter/year bars (no look-ahead).
 */
@UtilityClass
public class CompletedCandleSelector {

  /**
   * End of the first week of the month after the monthly signal. A month that starts on Saturday or
   * Sunday uses the following Monday-Sunday week.
   */
  public static LocalDate firstConfirmationWeekEnd(LocalDate monthlySignalDate) {
    LocalDate firstOfNextMonth = YearMonth.from(monthlySignalDate).plusMonths(1).atDay(1);
    LocalDate weekMonday =
        firstOfNextMonth.getDayOfWeek().getValue() >= DayOfWeek.SATURDAY.getValue()
            ? firstOfNextMonth.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
            : firstOfNextMonth.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    return weekMonday.plusDays(6);
  }

  /** End date of the last completed candle of {@code timeFrame}; DAILY uses the as-of date. */
  public static LocalDate completedEnd(TimeFrame timeFrame, LocalDate asOfDate) {
    return switch (timeFrame) {
      case DAILY -> asOfDate;
      case WEEKLY -> completedWeeklyEnd(asOfDate);
      case MONTHLY -> completedMonthlyEnd(asOfDate);
      case QUARTERLY -> completedQuarterlyEnd(asOfDate, false);
      case YEARLY -> completedYearlyEnd(asOfDate, false);
    };
  }

  /** Last completed Sunday on or before the as-of date. Weekly candles start on Monday. */
  public static LocalDate completedWeeklyEnd(LocalDate asOfDate) {
    return asOfDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY));
  }

  public static LocalDate completedMonthlyEnd(LocalDate asOfDate) {
    YearMonth yearMonth = YearMonth.from(asOfDate);
    if (!asOfDate.equals(yearMonth.atEndOfMonth())) {
      yearMonth = yearMonth.minusMonths(1);
    }
    return yearMonth.atEndOfMonth();
  }

  public static LocalDate completedQuarterlyEnd(LocalDate asOfDate, boolean useRunning) {
    LocalDate monthEnd = completedMonthlyEnd(asOfDate);
    if (useRunning) {
      return monthEnd;
    }
    int month = monthEnd.getMonthValue();
    if (month % 3 == 0) {
      return monthEnd;
    }
    return YearMonth.from(monthEnd).minusMonths(month % 3).atEndOfMonth();
  }

  public static LocalDate completedYearlyEnd(LocalDate asOfDate, boolean useRunning) {
    LocalDate monthEnd = completedMonthlyEnd(asOfDate);
    if (useRunning) {
      return monthEnd;
    }
    if (monthEnd.getMonth() == Month.DECEMBER) {
      return monthEnd;
    }
    return LocalDate.of(monthEnd.getYear() - 1, Month.DECEMBER, 31);
  }
}
