package com.equityseer.service.trading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;

import com.equityseer.config.MultiTimeframeStrategyConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.entity.trading.StrategyFMatch;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.service.technical.TechnicalAnalysisService;
import com.equityseer.service.technical.TechnicalAnalysisServiceImpl;
import com.equityseer.type.TimeFrame;
import com.equityseer.util.CompletedCandleSelector;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class StrategyFAnalyzerTest {

  private static final String SYMBOL = "TCS";
  private static final LocalDate SIGNAL_DATE = LocalDate.of(2026, 2, 28);
  private static final LocalDate WEEK_MONDAY = LocalDate.of(2026, 2, 16);
  private static final LocalDate MONTH_START = LocalDate.of(2026, 1, 1);
  private static final MultiTimeframeStrategyConfig CONFIG =
      MultiTimeframeStrategyConfig.builder().build();

  private final StrategyFAnalyzer rules = new StrategyFAnalyzer(null, null, null);

  @Mock private StockOHLCVService stockOHLCVService;

  @Spy
  private TechnicalAnalysisService technicalAnalysisService = new TechnicalAnalysisServiceImpl();

  @Test
  void completedWeekOnSaturdayUsesPreviousSunday() {
    assertThat(CompletedCandleSelector.completedWeeklyEnd(SIGNAL_DATE))
        .isEqualTo(LocalDate.of(2026, 2, 22));
  }

  @Test
  void freshTrendRequiresCurrentTrendAndPreviousWeekOff() {
    StrategyFAnalyzer.TrendWindow fresh = window(120, 100, 110, 105, 106, 100, 102);
    StrategyFAnalyzer.TrendWindow alreadyOn = window(120, 112, 110, 108, 106, 100, 102);
    assertThat(rules.freshTrend(fresh)).isTrue();
    assertThat(rules.freshTrend(alreadyOn)).isFalse();
  }

  @Test
  void yearlyUpRequiresHigherCloseAndGreenYear() {
    assertThat(rules.yearlyUp(new StrategyFAnalyzer.YearWindow(2025, 200, 150, 180))).isTrue();
    assertThat(rules.yearlyUp(new StrategyFAnalyzer.YearWindow(2025, 170, 150, 180))).isFalse();
    assertThat(rules.yearlyUp(new StrategyFAnalyzer.YearWindow(2025, 200, 210, 180))).isFalse();
  }

  @Test
  void evaluateMatchesWhenAllFiltersPass() {
    stubPassingMarket();
    StrategyFMatch match = evaluateSymbol(freshWeekly(), liquidMonthly(), upYear(), true);
    assertThat(match.isHasSufficientData()).isTrue();
    assertThat(match.isMatched()).isTrue();
    assertThat(match.getStopLossPercent()).isEqualTo(15.0);
    assertThat(match.getExitRule()).isEqualTo(StrategyFAnalyzer.EXIT_RULE);
    assertThat(match.getWeekDate()).isEqualTo(WEEK_MONDAY);
  }

  @Test
  void evaluateRejectsWhenWeeklyTrendWasAlreadyOn() {
    stubPassingMarket();
    StrategyFMatch match = evaluateSymbol(alreadyOnWeekly(), liquidMonthly(), upYear(), false);
    assertThat(match.isMatched()).isFalse();
  }

  @Test
  void evaluateRejectsWhenMarketIsNotBullish() {
    stubMarket(false);
    StrategyFMatch match = evaluateSymbol(freshWeekly(), liquidMonthly(), upYear(), true);
    assertThat(match.isMatched()).isFalse();
    assertThat(match.isMarketBullish()).isFalse();
  }

  @Test
  void evaluateRejectsWhenYearlyCandleIsRed() {
    stubPassingMarket();
    List<StockOHLCV> redYear =
        List.of(candle(LocalDate.of(2025, 1, 1), 210, 220, 180, 200, 1_000L), priorYear());
    StrategyFMatch match = evaluateSymbol(freshWeekly(), liquidMonthly(), redYear, true);
    assertThat(match.isMatched()).isFalse();
  }

  private StrategyFMatch evaluateSymbol(
      List<StockOHLCV> weekly,
      List<StockOHLCV> monthly,
      List<StockOHLCV> yearly,
      boolean freshWeekly) {
    LocalDate weekEnd = LocalDate.of(2026, 2, 22);
    LocalDate monthlyEnd = LocalDate.of(2026, 1, 31);
    LocalDate yearlyEnd = LocalDate.of(2025, 12, 31);
    when(stockOHLCVService.get(eq(SYMBOL), eq(TimeFrame.WEEKLY), anyInt(), eq(weekEnd)))
        .thenReturn(weekly);
    when(stockOHLCVService.get(eq(SYMBOL), eq(TimeFrame.MONTHLY), anyInt(), eq(monthlyEnd)))
        .thenReturn(monthly);
    when(stockOHLCVService.get(eq(SYMBOL), eq(TimeFrame.YEARLY), anyInt(), eq(yearlyEnd)))
        .thenReturn(yearly);
    if (freshWeekly) {
      stubTrend(SYMBOL, weekly, true);
    } else {
      stubEma(SYMBOL, weekly, 10, 110, 108, 106);
      stubEma(SYMBOL, weekly, 20, 100, 102);
    }
    stubTrend(SYMBOL, monthly, true);
    return wired().evaluate(SYMBOL, SIGNAL_DATE, CONFIG);
  }

  private void stubPassingMarket() {
    stubMarket(true);
  }

  private void stubMarket(boolean bullish) {
    LocalDate weekEnd = LocalDate.of(2026, 2, 22);
    List<StockOHLCV> weekly = freshWeekly();
    when(stockOHLCVService.get(
            eq(StrategyFAnalyzer.MARKET_SYMBOL), eq(TimeFrame.WEEKLY), anyInt(), eq(weekEnd)))
        .thenReturn(weekly);
    stubTrend(StrategyFAnalyzer.MARKET_SYMBOL, weekly, bullish);
  }

  private void stubTrend(String symbol, List<StockOHLCV> candles, boolean bullish) {
    if (bullish) {
      stubEma(symbol, candles, 10, 110, 105, 106);
      stubEma(symbol, candles, 20, 100, 102);
    } else {
      stubEma(symbol, candles, 10, 90, 92, 94);
      stubEma(symbol, candles, 20, 100, 101);
    }
  }

  private void stubEma(String symbol, List<StockOHLCV> candles, int period, double... values) {
    List<TechnicalIndicator<Double>> indicators = new ArrayList<>();
    for (double value : values) {
      TechnicalIndicator<Double> indicator = new TechnicalIndicator<>();
      indicator.setValue(value);
      indicators.add(indicator);
    }
    doReturn(indicators)
        .when(technicalAnalysisService)
        .calculateEMA(eq(symbol), eq(candles), eq(period));
  }

  private StrategyFAnalyzer wired() {
    return new StrategyFAnalyzer(
        stockOHLCVService,
        technicalAnalysisService,
        new MonthlyTurnoverFilter(technicalAnalysisService));
  }

  private static StrategyFAnalyzer.TrendWindow window(
      double close,
      double prevClose,
      double ema10,
      double prevEma10,
      double prevPrevEma10,
      double ema20,
      double prevEma20) {
    return new StrategyFAnalyzer.TrendWindow(
        List.of(), close, prevClose, ema10, prevEma10, prevPrevEma10, ema20, prevEma20);
  }

  private static List<StockOHLCV> freshWeekly() {
    return weekly(120, 100);
  }

  private static List<StockOHLCV> alreadyOnWeekly() {
    return weekly(120, 112);
  }

  private static List<StockOHLCV> weekly(double close, double previousClose) {
    List<StockOHLCV> candles = new ArrayList<>();
    candles.add(candle(WEEK_MONDAY, close - 2, close + 2, close - 4, close, 1_000L));
    candles.add(
        candle(
            WEEK_MONDAY.minusWeeks(1),
            previousClose,
            previousClose + 1,
            previousClose - 1,
            previousClose,
            1_000L));
    for (int i = 2; i < 8; i++) {
      candles.add(candle(WEEK_MONDAY.minusWeeks(i), 100, 101, 99, 100, 1_000L));
    }
    return candles;
  }

  private static List<StockOHLCV> liquidMonthly() {
    List<StockOHLCV> candles = new ArrayList<>();
    candles.add(candle(MONTH_START, 118, 122, 116, 120, 1_000_000L));
    for (int i = 1; i < 12; i++) {
      candles.add(candle(MONTH_START.minusMonths(i), 100, 104, 98, 110, 1_000_000L));
    }
    return candles;
  }

  private static List<StockOHLCV> upYear() {
    return List.of(candle(LocalDate.of(2025, 1, 1), 150, 210, 140, 200, 1_000L), priorYear());
  }

  private static StockOHLCV priorYear() {
    return candle(LocalDate.of(2024, 1, 1), 160, 190, 150, 180, 1_000L);
  }

  private static StockOHLCV candle(
      LocalDate date, double open, double high, double low, double close, long volume) {
    StockOHLCV candle = new StockOHLCV();
    candle.setSymbol(SYMBOL);
    candle.setDate(date);
    candle.setOpen(BigDecimal.valueOf(open));
    candle.setHigh(BigDecimal.valueOf(high));
    candle.setLow(BigDecimal.valueOf(low));
    candle.setClose(BigDecimal.valueOf(close));
    candle.setVolume(volume);
    return candle;
  }
}
