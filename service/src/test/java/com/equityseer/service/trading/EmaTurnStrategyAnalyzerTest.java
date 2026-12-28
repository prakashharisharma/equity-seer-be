package com.equityseer.service.trading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;

import com.equityseer.config.MultiTimeframeStrategyConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.entity.trading.EmaTurnMatch;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.service.technical.TechnicalAnalysisService;
import com.equityseer.service.technical.TechnicalAnalysisServiceImpl;
import com.equityseer.service.trading.EmaTurnStrategyAnalyzer.CandleWindow;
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
class EmaTurnStrategyAnalyzerTest {

  private static final String SYMBOL = "TCS";
  private static final LocalDate SIGNAL_DATE = LocalDate.of(2026, 1, 31);
  private static final long TEN_CRORE = 100_000_000L;
  private static final double MONTHLY_CLOSE = 200.0;
  private static final long SMA10_AT_TEN_CRORE_TURNOVER = TEN_CRORE / 200L;

  private final EmaTurnStrategyAnalyzer analyzer = new EmaTurnStrategyAnalyzer(null, null, null);

  @Mock private StockOHLCVService stockOHLCVService;

  @Spy
  private TechnicalAnalysisService technicalAnalysisService = new TechnicalAnalysisServiceImpl();

  @Test
  void ey_matchesWhenEmaTurnsUpAfterOneDecline() {
    assertThat(analyzer.matchesEy(window(110, 97, 105, 98, 99, 101, 102, 90, 92, 94))).isTrue();
  }

  @Test
  void ey_rejectsWhenPreviousEmaWasNotLowerThanPrevPrev() {
    assertThat(analyzer.matchesEy(window(110, 100, 105, 101, 99, 101, 102, 90, 92, 94))).isFalse();
  }

  @Test
  void eq_requiresThreeStepEmaDeclineBeforeTurn() {
    assertThat(analyzer.matchesEq(window(110, 97, 105, 98, 99, 101, 103, 90, 92, 94))).isTrue();
    assertThat(analyzer.matchesEq(window(110, 97, 105, 98, 102, 101, 103, 90, 92, 94))).isFalse();
  }

  @Test
  void em_matchesThreePrevEmaDecreasing() {
    assertThat(analyzer.matchesEm(window(110, 97, 105, 98, 99, 101, 103, 95, 94, 93))).isTrue();
  }

  @Test
  void em_matchesPrevThreeLowerLows() {
    assertThat(analyzer.matchesEm(window(110, 100, 105, 101, 102, 100, 99, 90, 92, 94))).isTrue();
  }

  @Test
  void em_matchesTwoPrevEmaDecreasingAndThreePrevRed() {
    CandleWindow window =
        new CandleWindow(100, 110, 102, 98, 103, 99, 104, 100, 95, 94, 96, 105, 101, 103, 102);
    assertThat(analyzer.matchesEm(window)).isTrue();
  }

  @Test
  void eyEqEm_requireCloseMoreThanTwoPointFivePercentAboveEma5() {
    assertThat(analyzer.matchesEy(window(107.6, 97, 105, 98, 99, 101, 102, 90, 92, 94))).isFalse();
    assertThat(analyzer.matchesEy(window(107.7, 97, 105, 98, 99, 101, 102, 90, 92, 94))).isTrue();
    assertThat(analyzer.matchesEq(window(107.6, 97, 105, 98, 99, 101, 103, 90, 92, 94))).isFalse();
    assertThat(analyzer.matchesEm(window(107.6, 97, 105, 98, 99, 101, 103, 95, 94, 93))).isFalse();
  }

  @Test
  void em_rejectsWhenNoSetupBranchMatches() {
    assertThat(analyzer.matchesEm(window(110, 100, 105, 101, 100, 99, 98, 95, 94, 93))).isFalse();
  }

  @Test
  void em_rejectsWhenMonthlyCloseTimesVolumeSma10BelowTenCrore() {
    EmaTurnMatch match = evaluateMonthlyWithVolume(SMA10_AT_TEN_CRORE_TURNOVER - 1);
    assertThat(match.isHasSufficientData()).isTrue();
    assertThat(match.isMatched()).isFalse();
  }

  @Test
  void em_matchesWhenMonthlyCloseTimesVolumeSma10EqualsTenCrore() {
    EmaTurnMatch match = evaluateMonthlyWithVolume(SMA10_AT_TEN_CRORE_TURNOVER);
    assertThat(match.isHasSufficientData()).isTrue();
    assertThat(match.isMatched()).isTrue();
  }

  @Test
  void em_matchesWhenMonthlyCloseTimesVolumeSma10AboveTenCrore() {
    EmaTurnMatch match = evaluateMonthlyWithVolume(SMA10_AT_TEN_CRORE_TURNOVER + 1);
    assertThat(match.isHasSufficientData()).isTrue();
    assertThat(match.isMatched()).isTrue();
  }

  @Test
  void em_rejectsWhenMonthlyVolumeSma10CannotBeComputed() {
    EmaTurnStrategyAnalyzer monthlyAnalyzer = monthlyAnalyzer();
    List<StockOHLCV> candles = monthlyEmCandles(SMA10_AT_TEN_CRORE_TURNOVER).subList(0, 9);
    stubMonthlyEvaluation(candles);

    EmaTurnMatch match =
        monthlyAnalyzer.evaluateMonthly(
            SYMBOL, SIGNAL_DATE, MultiTimeframeStrategyConfig.builder().build());

    assertThat(match.isHasSufficientData()).isTrue();
    assertThat(match.isMatched()).isFalse();
  }

  private EmaTurnMatch evaluateMonthlyWithVolume(long monthlyVolume) {
    EmaTurnStrategyAnalyzer monthlyAnalyzer = monthlyAnalyzer();
    List<StockOHLCV> candles = monthlyEmCandles(monthlyVolume);
    stubMonthlyEvaluation(candles);
    return monthlyAnalyzer.evaluateMonthly(
        SYMBOL, SIGNAL_DATE, MultiTimeframeStrategyConfig.builder().build());
  }

  private EmaTurnStrategyAnalyzer monthlyAnalyzer() {
    return new EmaTurnStrategyAnalyzer(
        stockOHLCVService,
        technicalAnalysisService,
        new MonthlyTurnoverFilter(technicalAnalysisService));
  }

  private void stubMonthlyEvaluation(List<StockOHLCV> candles) {
    when(stockOHLCVService.get(eq(SYMBOL), eq(TimeFrame.MONTHLY), anyInt(), eq(SIGNAL_DATE)))
        .thenReturn(candles);
    doReturn(matchingEmEma5())
        .when(technicalAnalysisService)
        .calculateEMA(eq(SYMBOL), eq(candles), anyInt());
  }

  private static List<TechnicalIndicator<Double>> matchingEmEma5() {
    return List.of(ema(105), ema(98), ema(99), ema(101));
  }

  private static TechnicalIndicator<Double> ema(double value) {
    TechnicalIndicator<Double> indicator = new TechnicalIndicator<>();
    indicator.setValue(value);
    return indicator;
  }

  private static List<StockOHLCV> monthlyEmCandles(long volume) {
    List<StockOHLCV> candles = new ArrayList<>();
    candles.add(
        candle(
            SIGNAL_DATE,
            MONTHLY_CLOSE - 1,
            MONTHLY_CLOSE + 1,
            MONTHLY_CLOSE - 2,
            MONTHLY_CLOSE,
            volume));
    candles.add(candle(SIGNAL_DATE.minusMonths(1), 98, 99, 95, 97, volume));
    candles.add(candle(SIGNAL_DATE.minusMonths(2), 98, 99, 94, 97, volume));
    candles.add(candle(SIGNAL_DATE.minusMonths(3), 98, 99, 93, 97, volume));
    for (int i = 4; i < 10; i++) {
      candles.add(candle(SIGNAL_DATE.minusMonths(i), 98, 99, 93, 97, volume));
    }
    return candles;
  }

  private static StockOHLCV candle(
      LocalDate date, double open, double high, double low, double close, long volume) {
    StockOHLCV ohlcv = new StockOHLCV();
    ohlcv.setSymbol(SYMBOL);
    ohlcv.setDate(date);
    ohlcv.setOpen(BigDecimal.valueOf(open));
    ohlcv.setHigh(BigDecimal.valueOf(high));
    ohlcv.setLow(BigDecimal.valueOf(low));
    ohlcv.setClose(BigDecimal.valueOf(close));
    ohlcv.setVolume(volume);
    return ohlcv;
  }

  private static CandleWindow window(
      double close,
      double prevClose,
      double ema5,
      double prevEma5,
      double prevPrevEma5,
      double prevPrevPrevEma5,
      double unused,
      double prevLow,
      double prevPrevLow,
      double prevPrevPrevLow) {
    return new CandleWindow(
        close - 1,
        close,
        prevClose + 1,
        prevClose,
        prevClose + 1,
        prevClose,
        prevClose + 1,
        prevClose,
        prevLow,
        prevPrevLow,
        prevPrevPrevLow,
        ema5,
        prevEma5,
        prevPrevEma5,
        prevPrevPrevEma5);
  }
}
