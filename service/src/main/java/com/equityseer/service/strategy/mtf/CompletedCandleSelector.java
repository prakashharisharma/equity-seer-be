package com.equityseer.service.strategy.mtf;

import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import lombok.experimental.UtilityClass;

/**
 * Selects as-of dates for completed higher-timeframe candles so historical evaluation does not use
 * running quarter/year bars (no look-ahead).
 */
@UtilityClass
public class CompletedCandleSelector {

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
