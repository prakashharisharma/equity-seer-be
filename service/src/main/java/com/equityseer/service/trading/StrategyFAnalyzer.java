package com.equityseer.service.trading;

import com.equityseer.config.MultiTimeframeStrategyConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.entity.trading.StrategyFMatch;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.service.technical.TechnicalAnalysisService;
import com.equityseer.type.TimeFrame;
import com.equityseer.util.CompletedCandleSelector;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class StrategyFAnalyzer {

  static final String MARKET_SYMBOL = "NIFTYBEES";
  static final double STOP_LOSS_PERCENT = 15.0;
  static final String EXIT_RULE = "WEEKLY_CLOSE_BELOW_EMA20";
  private static final int WEEKLY_FETCH_COUNT = 60;
  private static final int YEARLY_FETCH_COUNT = 5;
  private static final int EMA10 = 10;
  private static final int EMA20 = 20;

  private final StockOHLCVService stockOHLCVService;
  private final TechnicalAnalysisService technicalAnalysisService;
  private final MonthlyTurnoverFilter monthlyTurnoverFilter;

  /**
   * Strategy F: fresh weekly EMA10/EMA20 trend, with NIFTYBEES, yearly, and monthly filters.
   *
   * <p>Entry is the next weekly open. Stop loss is 15% below entry. Exit is the next weekly open
   * after a weekly close below EMA20.
   */
  public StrategyFMatch evaluate(
      String symbol, LocalDate signalDate, MultiTimeframeStrategyConfig config) {
    LocalDate weekEnd = CompletedCandleSelector.completedWeeklyEnd(signalDate);
    LocalDate weekFriday = weekEnd.minusDays(2);
    LocalDate monthlyEnd = CompletedCandleSelector.completedMonthlyEnd(weekFriday);
    LocalDate yearlyEnd = CompletedCandleSelector.completedYearlyEnd(weekFriday, false);

    TrendWindow weekly = weeklyWindow(symbol, weekEnd, config);
    TrendWindow monthly = monthlyWindow(symbol, monthlyEnd, config);
    YearWindow yearly = yearlyWindow(symbol, yearlyEnd);
    if (weekly == null || monthly == null || yearly == null) {
      return StrategyFMatch.insufficientData();
    }

    boolean marketBullish = marketAllows(weekEnd, config);
    boolean matched =
        marketBullish
            && freshTrend(weekly)
            && trend(monthly)
            && monthlyTurnoverFilter.hasMinimumMonthlyTurnover(symbol, monthly.candles)
            && yearlyUp(yearly);

    return StrategyFMatch.builder()
        .symbol(symbol)
        .weekDate(weekly.candles.getFirst().getDate())
        .weekClose(weekly.close)
        .weekEma10(weekly.ema10)
        .weekEma20(weekly.ema20)
        .prevWeekEma10(weekly.prevEma10)
        .monthlyDate(monthly.candles.getFirst().getDate())
        .monthlyClose(monthly.close)
        .monthlyEma10(monthly.ema10)
        .monthlyEma20(monthly.ema20)
        .yearlyYear(yearly.year)
        .yearlyClose(yearly.close)
        .yearlyOpen(yearly.open)
        .priorYearClose(yearly.priorClose)
        .marketBullish(marketBullish)
        .score(weekly.ema20 > 0 ? weekly.close / weekly.ema20 - 1.0 : 0)
        .stopLossPercent(STOP_LOSS_PERCENT)
        .exitRule(EXIT_RULE)
        .matched(matched)
        .hasSufficientData(true)
        .build();
  }

  public boolean marketAllows(LocalDate signalDate, MultiTimeframeStrategyConfig config) {
    LocalDate weekEnd = CompletedCandleSelector.completedWeeklyEnd(signalDate);
    TrendWindow market = weeklyWindow(MARKET_SYMBOL, weekEnd, config);
    return market != null && trend(market);
  }

  boolean freshTrend(TrendWindow weekly) {
    return trend(weekly) && !previousTrend(weekly);
  }

  boolean trend(TrendWindow window) {
    return window.close > window.ema10
        && window.ema10 > window.ema20
        && window.ema10 > window.prevEma10;
  }

  boolean previousTrend(TrendWindow window) {
    return window.prevClose > window.prevEma10
        && window.prevEma10 > window.prevEma20
        && window.prevEma10 > window.prevPrevEma10;
  }

  boolean yearlyUp(YearWindow yearly) {
    return yearly.close > yearly.priorClose && yearly.close > yearly.open;
  }

  private TrendWindow weeklyWindow(
      String symbol, LocalDate weekEnd, MultiTimeframeStrategyConfig config) {
    List<StockOHLCV> candles =
        stockOHLCVService.get(symbol, TimeFrame.WEEKLY, WEEKLY_FETCH_COUNT, weekEnd);
    if (!dated(candles, weekEnd.minusDays(6))) {
      return null;
    }
    return trendWindow(symbol, candles, config);
  }

  private TrendWindow monthlyWindow(
      String symbol, LocalDate monthlyEnd, MultiTimeframeStrategyConfig config) {
    List<StockOHLCV> candles =
        stockOHLCVService.get(symbol, TimeFrame.MONTHLY, config.getMonthlyFetchCount(), monthlyEnd);
    if (!dated(candles, monthlyEnd.withDayOfMonth(1))) {
      return null;
    }
    return trendWindow(symbol, candles, config);
  }

  private YearWindow yearlyWindow(String symbol, LocalDate yearlyEnd) {
    List<StockOHLCV> candles =
        stockOHLCVService.get(symbol, TimeFrame.YEARLY, YEARLY_FETCH_COUNT, yearlyEnd);
    if (candles == null || candles.size() < 2) {
      return null;
    }
    StockOHLCV current = candles.get(0);
    StockOHLCV previous = candles.get(1);
    if (current.getDate() == null || current.getDate().getYear() != yearlyEnd.getYear()) {
      return null;
    }
    return new YearWindow(
        current.getDate().getYear(),
        value(current.getClose()),
        value(current.getOpen()),
        value(previous.getClose()));
  }

  private TrendWindow trendWindow(
      String symbol, List<StockOHLCV> candles, MultiTimeframeStrategyConfig config) {
    List<TechnicalIndicator<Double>> ema10 =
        technicalAnalysisService.calculateEMA(symbol, candles, config.getEma10Period());
    List<TechnicalIndicator<Double>> ema20 =
        technicalAnalysisService.calculateEMA(symbol, candles, config.getEma20Period());
    if (ema10 == null || ema20 == null || ema10.size() < 3 || ema20.size() < 2) {
      return null;
    }
    return new TrendWindow(
        candles,
        value(candles.get(0).getClose()),
        value(candles.get(1).getClose()),
        emaValue(ema10, 0),
        emaValue(ema10, 1),
        emaValue(ema10, 2),
        emaValue(ema20, 0),
        emaValue(ema20, 1));
  }

  private static boolean dated(List<StockOHLCV> candles, LocalDate expected) {
    return candles != null && candles.size() >= 3 && expected.equals(candles.getFirst().getDate());
  }

  private static double value(BigDecimal number) {
    return number.doubleValue();
  }

  private static double emaValue(List<TechnicalIndicator<Double>> values, int index) {
    Double value = values.get(index).getValue();
    return value != null ? value : 0.0;
  }

  record TrendWindow(
      List<StockOHLCV> candles,
      double close,
      double prevClose,
      double ema10,
      double prevEma10,
      double prevPrevEma10,
      double ema20,
      double prevEma20) {}

  record YearWindow(int year, double close, double open, double priorClose) {}
}
