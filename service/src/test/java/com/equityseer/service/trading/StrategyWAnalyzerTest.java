package com.equityseer.service.trading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;

import com.equityseer.config.MultiTimeframeStrategyConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.entity.trading.StrategyWMatch;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.service.technical.TechnicalAnalysisService;
import com.equityseer.service.technical.TechnicalAnalysisServiceImpl;
import com.equityseer.type.StrategyWConfirmationType;
import com.equityseer.type.StrategyWStatus;
import com.equityseer.type.TimeFrame;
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
class StrategyWAnalyzerTest {

  private static final String SYMBOL = "TCS";
  private static final LocalDate SIGNAL_WEEK = LocalDate.of(2026, 2, 16);
  private static final LocalDate SIGNAL_WEEK_END = LocalDate.of(2026, 2, 22);
  private static final LocalDate NEXT_WEEK = LocalDate.of(2026, 2, 23);
  private static final LocalDate NEXT_WEEK_END = LocalDate.of(2026, 3, 1);
  private static final LocalDate HOLD_WEEK = LocalDate.of(2026, 3, 2);
  private static final LocalDate HOLD_WEEK_END = LocalDate.of(2026, 3, 8);
  private static final MultiTimeframeStrategyConfig CONFIG =
      MultiTimeframeStrategyConfig.builder().build();

  private final StrategyWAnalyzer rules = new StrategyWAnalyzer(null, null);

  @Mock private StockOHLCVService stockOHLCVService;

  @Spy
  private TechnicalAnalysisService technicalAnalysisService = new TechnicalAnalysisServiceImpl();

  @Test
  void ema5SlopeReversalRequiresPriorDeclineAndCurrentRise() {
    assertThat(rules.ema5SlopeReversal(100, 98, 99)).isTrue();
    assertThat(rules.ema5SlopeReversal(100, 99, 98)).isFalse();
    assertThat(rules.ema5SlopeReversal(98, 98, 99)).isFalse();
  }

  @Test
  void closeAboveEma5RequiresAtLeastOnePointTwoPercent() {
    assertThat(rules.closeAboveEma5(101.2, 100)).isTrue();
    assertThat(rules.closeAboveEma5(101.19, 100)).isFalse();
    assertThat(rules.closeAboveEma5(10, 0)).isFalse();
  }

  @Test
  void previousCloseMustBeBelowPreviousEma5() {
    assertThat(rules.previousCloseBelowEma5(97, 98)).isTrue();
    assertThat(rules.previousCloseBelowEma5(98, 98)).isFalse();
  }

  @Test
  void currentCloseMustBeAboveCurrentEma5() {
    assertThat(rules.currentCloseAboveEma5(100.1, 100)).isTrue();
    assertThat(rules.currentCloseAboveEma5(100, 100)).isFalse();
  }

  @Test
  void combinedSignalRequiresEveryMandatoryCondition() {
    assertThat(rules.signal(true, true, true, true)).isTrue();
    assertThat(rules.signal(false, true, true, true)).isFalse();
    assertThat(rules.signal(true, false, true, true)).isFalse();
    assertThat(rules.signal(true, true, false, true)).isFalse();
    assertThat(rules.signal(true, true, true, false)).isFalse();
  }

  @Test
  void closeAbovePrevMonthHighRequiresCloseStrictlyAboveHigh() {
    assertThat(rules.closeAbovePrevMonthHigh(101, 100.0)).isTrue();
    assertThat(rules.closeAbovePrevMonthHigh(100, 100.0)).isFalse();
    assertThat(rules.closeAbovePrevMonthHigh(99, 100.0)).isFalse();
    assertThat(rules.closeAbovePrevMonthHigh(101, null)).isFalse();
  }

  @Test
  void previousMonthEndUsesMonthBeforeWeekSunday() {
    assertThat(StrategyWAnalyzer.previousMonthEnd(SIGNAL_WEEK))
        .isEqualTo(LocalDate.of(2026, 1, 31));
    assertThat(StrategyWAnalyzer.previousMonthEnd(NEXT_WEEK)).isEqualTo(LocalDate.of(2026, 2, 28));
    assertThat(StrategyWAnalyzer.previousMonthEnd(LocalDate.of(2026, 3, 30)))
        .isEqualTo(LocalDate.of(2026, 3, 31));
  }

  @Test
  void confirmationTypeUsesSignalWeekCloseAbovePrevMonthHigh() {
    assertThat(rules.confirmationType(true))
        .isEqualTo(StrategyWConfirmationType.SIGNAL_WEEK_ABOVE_PREV_MONTH_HIGH);
    assertThat(rules.confirmationType(false)).isNull();
  }

  @Test
  void confirmationRequiresCloseOfAtLeastTen() {
    assertThat(rules.confirmationCloseAllowed(10)).isTrue();
    assertThat(rules.confirmationCloseAllowed(9.99)).isFalse();
    assertThat(rules.confirmsBreakout(12, 10.0)).isTrue();
    assertThat(rules.confirmsBreakout(9.5, 9.0)).isFalse();
  }

  @Test
  void etfLikeRecognizesFundsAndKeepsOperatingCompanies() {
    assertThat(StrategyWAnalyzer.etfLike("NIFTYBEES", "NIP IND ETF NIFTY BEES")).isTrue();
    assertThat(StrategyWAnalyzer.etfLike("BANKPSU", "MIRAEAMC - BANKPSU")).isTrue();
    assertThat(StrategyWAnalyzer.etfLike("OILIETF", "ICICIPRAMC - OILIETF")).isTrue();
    assertThat(StrategyWAnalyzer.etfLike("HDFCAMC", "HDFC AMC LIMITED")).isFalse();
    assertThat(StrategyWAnalyzer.etfLike("FIRSTCRY", "BRAINBEES SOLUTIONS LTD")).isFalse();
    assertThat(StrategyWAnalyzer.etfLike("TCS", "TATA CONSULTANCY SERVICES LTD")).isFalse();
  }

  @Test
  void evaluateKeepsSignalWeekBreakoutPendingUntilHoldWeek() {
    StrategyWMatch match = evaluateSignalWeek(pendingCandles(), signalEma5(), 100.0);
    assertPendingHold(
        match,
        StrategyWConfirmationType.SIGNAL_WEEK_ABOVE_PREV_MONTH_HIGH,
        SIGNAL_WEEK,
        SIGNAL_WEEK);
  }

  @Test
  void evaluateConfirmsWhenHoldWeekStaysAboveSignalWeekHigh() {
    StrategyWMatch match = evaluateHoldAfterSignalWeek(holdWeekCandles(103), 100.0);
    assertConfirmed(
        match,
        StrategyWConfirmationType.SIGNAL_WEEK_ABOVE_PREV_MONTH_HIGH,
        SIGNAL_WEEK,
        SIGNAL_WEEK);
  }

  @Test
  void evaluateExpiresWhenHoldWeekLosesSignalWeekHigh() {
    StrategyWMatch match = evaluateHoldAfterSignalWeek(holdWeekCandles(99), 100.0);
    assertThat(match.getFinalStatus()).isEqualTo(StrategyWStatus.EXPIRED);
    assertThat(match.getSignalWeek()).isEqualTo(SIGNAL_WEEK);
    assertThat(match.getConfirmationWeek()).isEqualTo(SIGNAL_WEEK);
    assertThat(match.isMatched()).isFalse();
  }

  @Test
  void evaluateKeepsUnconfirmedSignalPending() {
    StrategyWMatch match = evaluateSignalWeek(pendingCandles(), signalEma5(), 110.0);
    assertThat(match.isSignal()).isTrue();
    assertThat(match.isEma5SlopeReversal()).isTrue();
    assertThat(match.isCloseAboveEma5()).isTrue();
    assertThat(match.isPreviousCloseBelowEma5()).isTrue();
    assertThat(match.isCurrentCloseAboveEma5()).isTrue();
    assertThat(match.getFinalStatus()).isEqualTo(StrategyWStatus.PENDING);
    assertThat(match.getSignalWeek()).isEqualTo(SIGNAL_WEEK);
    assertThat(match.getConfirmationWeek()).isNull();
    assertThat(match.getConfirmationType()).isNull();
    assertThat(match.isMatched()).isFalse();
  }

  @Test
  void evaluateKeepsNextWeekBreakoutPendingUntilHoldWeek() {
    StrategyWMatch match = evaluateNextWeek(nextWeekCandles(103, 102), 110, 100);
    assertPendingHold(
        match, StrategyWConfirmationType.NEXT_WEEK_ABOVE_PREV_MONTH_HIGH, SIGNAL_WEEK, NEXT_WEEK);
  }

  @Test
  void evaluateConfirmsOnNextWeekAndKeepsOriginalSignalWeek() {
    StrategyWMatch match = evaluateHoldAfterNextWeek(holdAfterNextWeekCandles(104), 110, 100);
    assertThat(match.getFinalStatus()).isEqualTo(StrategyWStatus.CONFIRMED);
    assertThat(match.getConfirmationType())
        .isEqualTo(StrategyWConfirmationType.NEXT_WEEK_ABOVE_PREV_MONTH_HIGH);
    assertThat(match.getSignalWeek()).isEqualTo(SIGNAL_WEEK);
    assertThat(match.getConfirmationWeek()).isEqualTo(NEXT_WEEK);
    assertThat(match.getStrategyName()).isEqualTo("W");
    assertThat(match.isMatched()).isTrue();
  }

  @Test
  void evaluateExpiresWhenHoldWeekLosesNextWeekHigh() {
    StrategyWMatch match = evaluateHoldAfterNextWeek(holdAfterNextWeekCandles(99), 110, 100);
    assertThat(match.getFinalStatus()).isEqualTo(StrategyWStatus.EXPIRED);
    assertThat(match.getSignalWeek()).isEqualTo(SIGNAL_WEEK);
    assertThat(match.getConfirmationWeek()).isEqualTo(NEXT_WEEK);
    assertThat(match.isMatched()).isFalse();
  }

  @Test
  void evaluateExpiresWhenNextWeekConfirmationFails() {
    StrategyWMatch match = evaluateNextWeek(nextWeekCandles(100, 102), 110, 100);
    assertThat(match.getFinalStatus()).isEqualTo(StrategyWStatus.EXPIRED);
    assertThat(match.getSignalWeek()).isEqualTo(SIGNAL_WEEK);
    assertThat(match.getConfirmationWeek()).isNull();
    assertThat(match.isMatched()).isFalse();
  }

  @Test
  void evaluateReturnsInsufficientDataWhenHistoryIsShort() {
    when(stockOHLCVService.get(eq(SYMBOL), eq(TimeFrame.WEEKLY), anyInt(), eq(SIGNAL_WEEK_END)))
        .thenReturn(List.of());
    StrategyWMatch match = wired().evaluate(SYMBOL, SIGNAL_WEEK_END, CONFIG);
    assertThat(match.isHasSufficientData()).isFalse();
    assertThat(match.isMatched()).isFalse();
    assertThat(match.getStrategyName()).isEqualTo("W");
  }

  @Test
  void evaluateRejectsWhenSlopeReversalIsMissing() {
    StrategyWMatch match = evaluateSignalWeek(pendingCandles(), new double[] {100, 99, 98}, null);
    assertThat(match.isSignal()).isFalse();
    assertThat(match.isEma5SlopeReversal()).isFalse();
    assertThat(match.getFinalStatus()).isNull();
  }

  private StrategyWMatch evaluateSignalWeek(
      List<StockOHLCV> candles, double[] ema5, Double prevMonthHigh) {
    when(stockOHLCVService.get(eq(SYMBOL), eq(TimeFrame.WEEKLY), anyInt(), eq(SIGNAL_WEEK_END)))
        .thenReturn(candles);
    stubEma(SIGNAL_WEEK, 5, ema5);
    stubPriorWeekWithoutSignal(candles);
    if (prevMonthHigh != null) {
      stubPrevMonthHigh(LocalDate.of(2026, 1, 31), prevMonthHigh);
    }
    return wired().evaluate(SYMBOL, SIGNAL_WEEK_END, CONFIG);
  }

  private StrategyWMatch evaluateNextWeek(
      List<StockOHLCV> candles, double signalPrevMonthHigh, double nextPrevMonthHigh) {
    when(stockOHLCVService.get(eq(SYMBOL), eq(TimeFrame.WEEKLY), anyInt(), eq(NEXT_WEEK_END)))
        .thenReturn(candles);
    stubEma(NEXT_WEEK, 5, new double[] {101, 100, 98});
    stubEma(SIGNAL_WEEK, 5, signalEma5());
    stubPrevMonthHigh(LocalDate.of(2026, 1, 31), signalPrevMonthHigh);
    stubPrevMonthHigh(LocalDate.of(2026, 2, 28), nextPrevMonthHigh);
    return wired().evaluate(SYMBOL, NEXT_WEEK_END, CONFIG);
  }

  private StrategyWMatch evaluateHoldAfterSignalWeek(
      List<StockOHLCV> candles, double prevMonthHigh) {
    when(stockOHLCVService.get(eq(SYMBOL), eq(TimeFrame.WEEKLY), anyInt(), eq(NEXT_WEEK_END)))
        .thenReturn(candles);
    stubEma(NEXT_WEEK, 5, new double[] {101, 100, 98});
    stubEma(SIGNAL_WEEK, 5, signalEma5());
    stubPriorWeekWithoutSignal(pendingCandles());
    stubPrevMonthHigh(LocalDate.of(2026, 1, 31), prevMonthHigh);
    return wired().evaluate(SYMBOL, NEXT_WEEK_END, CONFIG);
  }

  private StrategyWMatch evaluateHoldAfterNextWeek(
      List<StockOHLCV> candles, double signalPrevMonthHigh, double confirmationPrevMonthHigh) {
    when(stockOHLCVService.get(eq(SYMBOL), eq(TimeFrame.WEEKLY), anyInt(), eq(HOLD_WEEK_END)))
        .thenReturn(candles);
    stubEma(HOLD_WEEK, 5, new double[] {101, 100, 98});
    stubEma(NEXT_WEEK, 5, new double[] {101, 100, 98});
    stubEma(SIGNAL_WEEK, 5, signalEma5());
    stubPrevMonthHigh(LocalDate.of(2026, 1, 31), signalPrevMonthHigh);
    stubPrevMonthHigh(LocalDate.of(2026, 2, 28), confirmationPrevMonthHigh);
    return wired().evaluate(SYMBOL, HOLD_WEEK_END, CONFIG);
  }

  private void stubPriorWeekWithoutSignal(List<StockOHLCV> candles) {
    LocalDate priorWeek = candles.get(1).getDate();
    stubEma(priorWeek, 5, new double[] {100, 99, 98});
  }

  private void stubPrevMonthHigh(LocalDate monthEnd, double high) {
    StockOHLCV month = candle(monthEnd.withDayOfMonth(1), 100, high, 99, 100);
    when(stockOHLCVService.get(eq(SYMBOL), eq(TimeFrame.MONTHLY), anyInt(), eq(monthEnd)))
        .thenReturn(List.of(month));
  }

  private void stubEma(LocalDate week, int period, double[] values) {
    List<TechnicalIndicator<Double>> indicators = new ArrayList<>();
    for (double value : values) {
      TechnicalIndicator<Double> indicator = new TechnicalIndicator<>();
      indicator.setValue(value);
      indicators.add(indicator);
    }
    doReturn(indicators)
        .when(technicalAnalysisService)
        .calculateEMA(
            eq(SYMBOL),
            argThat(list -> list != null && !list.isEmpty() && week.equals(list.get(0).getDate())),
            eq(period));
  }

  private StrategyWAnalyzer wired() {
    return new StrategyWAnalyzer(stockOHLCVService, technicalAnalysisService);
  }

  private static void assertPendingHold(
      StrategyWMatch match,
      StrategyWConfirmationType type,
      LocalDate signalWeek,
      LocalDate confirmationWeek) {
    assertThat(match.isHasSufficientData()).isTrue();
    assertThat(match.isSignal()).isTrue();
    assertThat(match.getFinalStatus()).isEqualTo(StrategyWStatus.PENDING);
    assertThat(match.getConfirmationType()).isEqualTo(type);
    assertThat(match.getSignalWeek()).isEqualTo(signalWeek);
    assertThat(match.getConfirmationWeek()).isEqualTo(confirmationWeek);
    assertThat(match.isMatched()).isFalse();
  }

  private static void assertConfirmed(
      StrategyWMatch match,
      StrategyWConfirmationType type,
      LocalDate signalWeek,
      LocalDate confirmationWeek) {
    assertThat(match.isHasSufficientData()).isTrue();
    assertThat(match.isSignal()).isTrue();
    assertThat(match.getFinalStatus()).isEqualTo(StrategyWStatus.CONFIRMED);
    assertThat(match.getConfirmationType()).isEqualTo(type);
    assertThat(match.getSignalWeek()).isEqualTo(signalWeek);
    assertThat(match.getConfirmationWeek()).isEqualTo(confirmationWeek);
    assertThat(match.getStrategyName()).isEqualTo("W");
    assertThat(match.isMatched()).isTrue();
  }

  private static double[] signalEma5() {
    return new double[] {100, 98, 99};
  }

  private static List<StockOHLCV> pendingCandles() {
    return signalWeekCandles(100, 104, 99, 102.2, 97, 96, 95);
  }

  private static List<StockOHLCV> nextWeekCandles(double nextClose, double nextOpen) {
    List<StockOHLCV> candles = new ArrayList<>();
    candles.add(candle(NEXT_WEEK, nextOpen, nextClose + 1, nextOpen - 1, nextClose));
    candles.addAll(pendingCandles());
    return candles;
  }

  private static List<StockOHLCV> holdWeekCandles(double holdClose) {
    List<StockOHLCV> candles = new ArrayList<>();
    candles.add(candle(NEXT_WEEK, holdClose, holdClose + 1, holdClose - 1, holdClose));
    candles.addAll(pendingCandles());
    return candles;
  }

  private static List<StockOHLCV> holdAfterNextWeekCandles(double holdClose) {
    List<StockOHLCV> candles = new ArrayList<>();
    candles.add(candle(HOLD_WEEK, holdClose, holdClose + 1, holdClose - 1, holdClose));
    candles.addAll(nextWeekCandles(103, 102));
    return candles;
  }

  private static List<StockOHLCV> signalWeekCandles(
      double open,
      double high,
      double low,
      double close,
      double prevClose,
      double prevLow,
      double prevPrevLow) {
    List<StockOHLCV> candles = new ArrayList<>();
    candles.add(candle(SIGNAL_WEEK, open, high, low, close));
    candles.add(candle(SIGNAL_WEEK.minusWeeks(1), prevClose, prevClose + 1, prevLow, prevClose));
    candles.add(
        candle(
            SIGNAL_WEEK.minusWeeks(2),
            prevPrevLow + 1,
            prevPrevLow + 2,
            prevPrevLow,
            prevPrevLow + 1));
    for (int i = 3; i < 24; i++) {
      candles.add(candle(SIGNAL_WEEK.minusWeeks(i), 100, 101, 99, 100));
    }
    return candles;
  }

  private static StockOHLCV candle(
      LocalDate date, double open, double high, double low, double close) {
    StockOHLCV candle = new StockOHLCV();
    candle.setSymbol(SYMBOL);
    candle.setDate(date);
    candle.setOpen(BigDecimal.valueOf(open));
    candle.setHigh(BigDecimal.valueOf(high));
    candle.setLow(BigDecimal.valueOf(low));
    candle.setClose(BigDecimal.valueOf(close));
    candle.setVolume(1_000L);
    return candle;
  }
}
