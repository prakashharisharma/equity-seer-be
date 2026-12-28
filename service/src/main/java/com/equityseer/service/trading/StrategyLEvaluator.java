package com.equityseer.service.trading;

import com.equityseer.config.StrategyLConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.entity.trading.StrategyLMatch;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.service.technical.TechnicalAnalysisService;
import com.equityseer.type.StrategyLStatus;
import com.equityseer.util.CompletedCandleSelector;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class StrategyLEvaluator {

  private final TechnicalAnalysisService technicalAnalysisService;

  StrategyLMatch evaluate(
      String symbol,
      LocalDate asOf,
      StrategyLConfig config,
      List<StockOHLCV> yearly,
      List<StockOHLCV> quarterly,
      List<StockOHLCV> monthly,
      List<StockOHLCV> weekly) {
    return evaluateMonth(
        symbol,
        asOf,
        CompletedCandleSelector.completedMonthlyEnd(asOf),
        config,
        yearly,
        quarterly,
        monthly,
        weekly);
  }

  StrategyLMatch evaluateMonth(
      String symbol,
      LocalDate asOf,
      LocalDate monthEnd,
      StrategyLConfig config,
      List<StockOHLCV> yearly,
      List<StockOHLCV> quarterly,
      List<StockOHLCV> monthly,
      List<StockOHLCV> weekly) {
    MonthlySetup setup = monthlySetup(symbol, monthEnd, config, yearly, quarterly, monthly);
    if (setup == null) {
      return StrategyLMatch.insufficientData();
    }
    if (!setup.passed()) {
      return setupMatch(symbol, setup, StrategyLStatus.SIGNAL, false, null);
    }
    return confirm(symbol, asOf, config, setup, weekly);
  }

  MonthlySetup monthlySetup(
      String symbol,
      LocalDate monthEnd,
      StrategyLConfig config,
      List<StockOHLCV> yearly,
      List<StockOHLCV> quarterly,
      List<StockOHLCV> monthly) {
    List<StockOHLCV> yearBars = completedYearly(yearly, monthEnd);
    List<StockOHLCV> quarterBars = completedQuarterly(quarterly, monthEnd);
    List<StockOHLCV> monthBars = completedMonthly(monthly, monthEnd);
    if (yearBars.size() < 2 || quarterBars.size() < 2 || monthBars.size() < 3) {
      return null;
    }
    YearlyView year = yearlyView(symbol, yearBars, config);
    QuarterlyView quarter = quarterlyView(symbol, quarterBars, config);
    MonthlyView month = monthlyView(symbol, monthBars, config);
    if (year == null || quarter == null || month == null) {
      return null;
    }
    return new MonthlySetup(monthEnd, month.candleDate, year, quarter, month);
  }

  private StrategyLMatch confirm(
      String symbol,
      LocalDate asOf,
      StrategyLConfig config,
      MonthlySetup setup,
      List<StockOHLCV> weekly) {
    LocalDate weekEnd = CompletedCandleSelector.completedWeeklyEnd(asOf);
    List<StockOHLCV> weeks = completedWeekly(weekly, weekEnd);
    List<StockOHLCV> window = weeksAfter(weeks, setup.monthEnd(), config.getSignalExpiryWeeks());
    Confirmation confirmation = firstConfirmation(symbol, config, weeks, window);
    if (confirmation != null) {
      return confirmed(symbol, setup, confirmation, weekEnd);
    }
    if (window.size() >= config.getSignalExpiryWeeks()) {
      return setupMatch(symbol, setup, StrategyLStatus.EXPIRED, false, null);
    }
    return setupMatch(symbol, setup, StrategyLStatus.PENDING, false, null);
  }

  private StrategyLMatch confirmed(
      String symbol, MonthlySetup setup, Confirmation confirmation, LocalDate weekEnd) {
    boolean current = confirmation.week().equals(weekMonday(weekEnd));
    return StrategyLMatch.builder()
        .strategyName(StrategyLMatch.STRATEGY_NAME)
        .symbol(symbol)
        .yearlyPassed(true)
        .quarterlyPassed(true)
        .monthlySeparationPassed(true)
        .monthlySignal(true)
        .weeklyConfirmed(true)
        .signalMonth(setup.candleDate())
        .confirmationWeek(confirmation.week())
        .status(StrategyLStatus.CONFIRMED)
        .matched(current)
        .hasSufficientData(true)
        .monthlySeparation(setup.month().separation())
        .weeklyAtr(confirmation.atr())
        .build();
  }

  Confirmation confirmation(
      String symbol, StrategyLConfig config, LocalDate monthEnd, List<StockOHLCV> weekly) {
    LocalDate expirySunday = lastSunday(monthEnd, config.getSignalExpiryWeeks());
    List<StockOHLCV> weeks = completedWeekly(weekly, expirySunday);
    List<StockOHLCV> window = weeksAfter(weeks, monthEnd, config.getSignalExpiryWeeks());
    return firstConfirmation(symbol, config, weeks, window);
  }

  int completedWeeksAfter(List<StockOHLCV> weekly, LocalDate monthEnd, LocalDate asOf) {
    List<StockOHLCV> weeks =
        completedWeekly(weekly, CompletedCandleSelector.completedWeeklyEnd(asOf));
    return weeksAfter(weeks, monthEnd, Integer.MAX_VALUE).size();
  }

  private static LocalDate lastSunday(LocalDate monthEnd, int weeks) {
    LocalDate sunday = monthEnd;
    int found = 0;
    while (found < weeks) {
      sunday = sunday.plusDays(1);
      if (sunday.getDayOfWeek() == java.time.DayOfWeek.SUNDAY && sunday.isAfter(monthEnd)) {
        found++;
      }
    }
    return sunday;
  }

  private Confirmation firstConfirmation(
      String symbol, StrategyLConfig config, List<StockOHLCV> weeks, List<StockOHLCV> window) {
    for (StockOHLCV week : window) {
      int index = indexOf(weeks, week.getDate());
      if (index < 0 || index + 1 >= weeks.size()) {
        continue;
      }
      Double ema = emaAt(symbol, weeks, config.getWeeklyEmaPeriod(), index);
      Double atr = atrAt(symbol, weeks, config.getWeeklyAtrPeriod(), index);
      if (ema == null || atr == null) {
        continue;
      }
      double close = week.getClose().doubleValue();
      double previousHigh = weeks.get(index + 1).getHigh().doubleValue();
      if (StrategyLRules.weeklyEntry(close, previousHigh, ema)) {
        return new Confirmation(week.getDate(), atr);
      }
    }
    return null;
  }

  private StrategyLMatch setupMatch(
      String symbol,
      MonthlySetup setup,
      StrategyLStatus status,
      boolean matched,
      LocalDate confirmationWeek) {
    return StrategyLMatch.builder()
        .strategyName(StrategyLMatch.STRATEGY_NAME)
        .symbol(symbol)
        .yearlyPassed(setup.year().passed())
        .quarterlyPassed(setup.quarter().passed())
        .monthlySeparationPassed(setup.month().separationPassed())
        .monthlySignal(setup.month().signal())
        .signalMonth(setup.candleDate())
        .confirmationWeek(confirmationWeek)
        .status(setup.passed() ? status : null)
        .matched(matched)
        .hasSufficientData(true)
        .monthlySeparation(setup.month().separation())
        .build();
  }

  private YearlyView yearlyView(String symbol, List<StockOHLCV> bars, StrategyLConfig config) {
    Double emaFast = emaAt(symbol, bars, config.getYearlyEmaFast(), 0);
    Double previous = emaAt(symbol, bars, config.getYearlyEmaFast(), 1);
    Double emaSlow = emaAt(symbol, bars, config.getYearlyEmaSlow(), 0);
    if (emaFast == null || previous == null || emaSlow == null) {
      return null;
    }
    double close = bars.get(0).getClose().doubleValue();
    return new YearlyView(
        StrategyLRules.yearlyFilter(close, emaFast, emaSlow, previous), close, emaFast, emaSlow);
  }

  private QuarterlyView quarterlyView(
      String symbol, List<StockOHLCV> bars, StrategyLConfig config) {
    Double emaFast = emaAt(symbol, bars, config.getQuarterlyEmaFast(), 0);
    Double previous = emaAt(symbol, bars, config.getQuarterlyEmaFast(), 1);
    Double emaMid = emaAt(symbol, bars, config.getQuarterlyEmaMid(), 0);
    Double emaSlow = emaAt(symbol, bars, config.getQuarterlyEmaSlow(), 0);
    Double adx = adxAt(symbol, bars, config.getQuarterlyAdxPeriod(), 0);
    if (emaFast == null || previous == null || emaMid == null || emaSlow == null) {
      return null;
    }
    if (config.isUseAdxFilter() && adx == null) {
      return null;
    }
    double close = bars.get(0).getClose().doubleValue();
    double adxValue = adx == null ? 0.0 : adx;
    boolean passed =
        StrategyLRules.quarterlyFilter(close, emaFast, emaMid, emaSlow, previous, adxValue, config);
    return new QuarterlyView(passed, adxValue);
  }

  private MonthlyView monthlyView(String symbol, List<StockOHLCV> bars, StrategyLConfig config) {
    Double emaFast = emaAt(symbol, bars, config.getMonthlyEmaFast(), 0);
    Double previous = emaAt(symbol, bars, config.getMonthlyEmaFast(), 1);
    Double twoAgo = emaAt(symbol, bars, config.getMonthlyEmaFast(), 2);
    Double emaSlow = emaAt(symbol, bars, config.getMonthlyEmaSlow(), 0);
    if (emaFast == null || previous == null || twoAgo == null || emaSlow == null) {
      return null;
    }
    StockOHLCV current = bars.get(0);
    StockOHLCV prior = bars.get(1);
    double close = current.getClose().doubleValue();
    double separation = StrategyLRules.separation(emaFast, emaSlow, close);
    boolean separated = StrategyLRules.separationPassed(separation, config);
    boolean signal =
        StrategyLRules.monthlySignal(
            prior.getClose().doubleValue(),
            prior.getOpen().doubleValue(),
            current.getOpen().doubleValue(),
            current.getHigh().doubleValue(),
            close,
            emaFast,
            previous,
            twoAgo,
            config);
    return new MonthlyView(current.getDate(), separated, signal, separation);
  }

  private Double emaAt(String symbol, List<StockOHLCV> bars, int period, int index) {
    List<TechnicalIndicator<Double>> values =
        technicalAnalysisService.calculateEMA(symbol, bars, period);
    return indicatorAt(values, index);
  }

  private Double atrAt(String symbol, List<StockOHLCV> bars, int period, int index) {
    return indicatorAt(technicalAnalysisService.calculateATR(symbol, bars, period), index);
  }

  private Double adxAt(String symbol, List<StockOHLCV> bars, int period, int index) {
    return indicatorAt(technicalAnalysisService.calculateADX(symbol, bars, period), index);
  }

  private static Double indicatorAt(List<TechnicalIndicator<Double>> values, int index) {
    if (values == null || values.size() <= index || values.get(index).getValue() == null) {
      return null;
    }
    return values.get(index).getValue();
  }

  static List<StockOHLCV> completedYearly(List<StockOHLCV> newestFirst, LocalDate monthEnd) {
    LocalDate yearEnd = CompletedCandleSelector.completedYearlyEnd(monthEnd, false);
    return dropUnfinished(newestFirst, yearEnd.withDayOfYear(1));
  }

  static List<StockOHLCV> completedQuarterly(List<StockOHLCV> newestFirst, LocalDate monthEnd) {
    LocalDate quarterEnd = CompletedCandleSelector.completedQuarterlyEnd(monthEnd, false);
    int month = ((quarterEnd.getMonthValue() - 1) / 3) * 3 + 1;
    return dropUnfinished(newestFirst, LocalDate.of(quarterEnd.getYear(), month, 1));
  }

  static List<StockOHLCV> completedMonthly(List<StockOHLCV> newestFirst, LocalDate monthEnd) {
    return dropUnfinished(newestFirst, monthEnd.withDayOfMonth(1));
  }

  static List<StockOHLCV> completedWeekly(List<StockOHLCV> newestFirst, LocalDate weekEnd) {
    return dropUnfinished(newestFirst, weekMonday(weekEnd));
  }

  private static List<StockOHLCV> dropUnfinished(
      List<StockOHLCV> newestFirst, LocalDate latestAllowed) {
    if (newestFirst == null || newestFirst.isEmpty()) {
      return List.of();
    }
    List<StockOHLCV> completed = new ArrayList<>();
    for (StockOHLCV candle : newestFirst) {
      if (!candle.getDate().isAfter(latestAllowed)) {
        completed.add(candle);
      }
    }
    return completed;
  }

  private static List<StockOHLCV> weeksAfter(
      List<StockOHLCV> newestFirst, LocalDate monthEnd, int limit) {
    List<StockOHLCV> after = new ArrayList<>();
    for (int i = newestFirst.size() - 1; i >= 0 && after.size() < limit; i--) {
      StockOHLCV week = newestFirst.get(i);
      LocalDate sunday = week.getDate().plusDays(6);
      if (sunday.isAfter(monthEnd)) {
        after.add(week);
      }
    }
    return after;
  }

  private static int indexOf(List<StockOHLCV> newestFirst, LocalDate date) {
    for (int i = 0; i < newestFirst.size(); i++) {
      if (newestFirst.get(i).getDate().equals(date)) {
        return i;
      }
    }
    return -1;
  }

  private static LocalDate weekMonday(LocalDate weekEnd) {
    return weekEnd.minusDays(6);
  }

  record MonthlySetup(
      LocalDate monthEnd,
      LocalDate candleDate,
      YearlyView year,
      QuarterlyView quarter,
      MonthlyView month) {
    boolean passed() {
      return year.passed() && quarter.passed() && month.separationPassed() && month.signal();
    }
  }

  record YearlyView(boolean passed, double close, double emaFast, double emaSlow) {}

  record QuarterlyView(boolean passed, double adx) {}

  record MonthlyView(
      LocalDate candleDate, boolean separationPassed, boolean signal, double separation) {}

  record Confirmation(LocalDate week, double atr) {}
}
