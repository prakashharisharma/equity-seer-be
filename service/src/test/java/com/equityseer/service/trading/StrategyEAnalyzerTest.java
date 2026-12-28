package com.equityseer.service.trading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.equityseer.config.MultiTimeframeStrategyConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.entity.trading.StrategyEMatch;
import com.equityseer.modal.ResistanceLevel;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.service.technical.ResistanceService;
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
class StrategyEAnalyzerTest {

  private static final String SYMBOL = "TCS";
  private static final LocalDate SIGNAL_DATE = LocalDate.of(2026, 1, 31);
  private static final long TEN_CRORE = 100_000_000L;
  private static final double MONTHLY_CLOSE = 200.0;
  private static final long SMA10_AT_TEN_CRORE = TEN_CRORE / 200L;

  private final StrategyEAnalyzer analyzer =
      new StrategyEAnalyzer(null, null, null, new ResistanceService());

  @Mock private StockOHLCVService stockOHLCVService;

  @Spy
  private TechnicalAnalysisService technicalAnalysisService = new TechnicalAnalysisServiceImpl();

  @Test
  void matchesReclaimAndEmaTurn() {
    assertThat(analyzer.matches(110, 97, 105, 98, 101)).isTrue();
  }

  @Test
  void rejectsWhenPreviousCloseDidNotReclaimEma5() {
    assertThat(analyzer.matches(110, 99, 105, 98, 101)).isFalse();
  }

  @Test
  void rejectsWhenCloseDoesNotReclaimEma5() {
    assertThat(analyzer.matches(104, 97, 105, 98, 101)).isFalse();
  }

  @Test
  void rejectsWhenPreviousEma5WasNotDecreasing() {
    assertThat(analyzer.matches(110, 97, 105, 98, 97)).isFalse();
  }

  @Test
  void rejectsWhenEma5IsNotIncreasing() {
    assertThat(analyzer.matches(110, 97, 98, 98, 101)).isFalse();
  }

  @Test
  void evaluate_rejectsWhenMonthlyTurnoverBelowTenCrore() {
    StrategyEMatch match = evaluateWithVolume(100_000L, 90_000L);
    assertThat(match.isHasSufficientData()).isTrue();
    assertThat(match.isMatched()).isFalse();
  }

  @Test
  void evaluate_matchesWhenRulesTurnoverAndIncreasingVolumePass() {
    StrategyEMatch match = evaluateWithVolumes(700_000L, 600_000L, 500_000L);
    assertThat(match.isHasSufficientData()).isTrue();
    assertThat(match.isMatched()).isTrue();
    assertThat(match.getSupports()).contains("INCREASING_VOLUME");
    assertThat(match.getConfidence()).isGreaterThan(0);
  }

  @Test
  void confidence_isHigherWhenMoreSupportsConfirmTheSetup() {
    int oneSupport = analyzer.confidence(110, 100, 105, "INCREASING_VOLUME");
    int twoSupports = analyzer.confidence(110, 100, 105, "MA_SUPPORT,INCREASING_VOLUME");

    assertThat(twoSupports).isGreaterThan(oneSupport);
    assertThat(analyzer.confidence(110, 100, 105, "EMA5xEMA20,MA_SUPPORT"))
        .isGreaterThanOrEqualTo(50);
  }

  @Test
  void evaluate_rejectsWhenNoAdditionalSupportIsPresent() {
    StrategyEMatch match = evaluateWithVolumes(600_000L, 600_000L, 600_000L);
    assertThat(match.isHasSufficientData()).isTrue();
    assertThat(match.isMatched()).isFalse();
  }

  @Test
  void additionalSupport_acceptsEma5CrossEma20() {
    List<StockOHLCV> candles = monthlyCandles(1_000L, 1_000L);
    stubEma(candles, 5, 105, 98, 101);
    stubEma(candles, 20, 100, 102);

    assertThat(
            wiredAnalyzer()
                .hasEma5CrossEma20(SYMBOL, candles, MultiTimeframeStrategyConfig.builder().build()))
        .isTrue();
  }

  @Test
  void additionalSupport_acceptsMovingAverageTouchFromAbove() {
    List<StockOHLCV> candles = monthlyCandles(1_000L, 1_000L);
    candles.get(0).setLow(BigDecimal.valueOf(99));
    candles.get(0).setClose(BigDecimal.valueOf(120));
    candles.get(1).setClose(BigDecimal.valueOf(110));
    doReturn(List.of(ema(100), ema(100)))
        .when(technicalAnalysisService)
        .calculateEMA(eq(SYMBOL), eq(candles), eq(50));

    assertThat(
            wiredAnalyzer()
                .hasMovingAverageSupport(
                    SYMBOL, candles, MultiTimeframeStrategyConfig.builder().build()))
        .isTrue();
  }

  @Test
  void additionalSupport_rejectsMovingAverageReclaimFromBelow() {
    List<StockOHLCV> candles = monthlyCandles(1_000L, 1_000L);
    candles.get(0).setLow(BigDecimal.valueOf(95));
    candles.get(0).setClose(BigDecimal.valueOf(120));
    candles.get(1).setClose(BigDecimal.valueOf(90));
    doReturn(List.of(ema(100), ema(100)))
        .when(technicalAnalysisService)
        .calculateEMA(eq(SYMBOL), eq(candles), eq(50));

    assertThat(
            wiredAnalyzer()
                .hasMovingAverageSupport(
                    SYMBOL, candles, MultiTimeframeStrategyConfig.builder().build()))
        .isFalse();
  }

  @Test
  void additionalSupport_acceptsTouchOfStrongestFlippedResistance() {
    ResistanceService resistanceService = mock(ResistanceService.class);
    List<StockOHLCV> candles = monthlyCandles(1_000L, 1_000L, 1_000L);
    candles.get(0).setLow(BigDecimal.valueOf(99));
    candles.get(0).setClose(BigDecimal.valueOf(110));
    candles.get(1).setClose(BigDecimal.valueOf(105));
    when(resistanceService.findAllResistances(eq(SYMBOL), anyList(), eq(60)))
        .thenReturn(
            List.of(
                new ResistanceLevel(100, 1.0, 5, List.of(SIGNAL_DATE)),
                new ResistanceLevel(90, 1.0, 3, List.of(SIGNAL_DATE))));

    assertThat(
            new StrategyEAnalyzer(null, null, null, resistanceService)
                .touchingFlippedResistance(SYMBOL, candles))
        .isTrue();
  }

  @Test
  void additionalSupport_rejectsWhenStrongestResistanceWasNotReached() {
    ResistanceService resistanceService = mock(ResistanceService.class);
    List<StockOHLCV> candles = monthlyCandles(1_000L, 1_000L, 1_000L);
    candles.get(0).setLow(BigDecimal.valueOf(108));
    candles.get(0).setClose(BigDecimal.valueOf(120));
    candles.get(1).setClose(BigDecimal.valueOf(105));
    when(resistanceService.findAllResistances(eq(SYMBOL), anyList(), eq(60)))
        .thenReturn(
            List.of(
                new ResistanceLevel(100, 1.0, 5, List.of(SIGNAL_DATE)),
                new ResistanceLevel(90, 1.0, 3, List.of(SIGNAL_DATE))));

    assertThat(
            new StrategyEAnalyzer(null, null, null, resistanceService)
                .touchingFlippedResistance(SYMBOL, candles))
        .isFalse();
  }

  @Test
  void additionalSupport_acceptsIncreasingVolume() {
    assertThat(analyzer.hasIncreasingVolume(monthlyCandles(3_000L, 2_000L, 1_000L))).isTrue();
    assertThat(analyzer.hasIncreasingVolume(monthlyCandles(2_001L, 1_000L, 1_000L))).isTrue();
    assertThat(analyzer.hasIncreasingVolume(monthlyCandles(2_000L, 1_000L, 1_000L))).isFalse();
    assertThat(analyzer.hasIncreasingVolume(monthlyCandles(1_500L, 1_000L, 1_200L))).isFalse();
  }

  @Test
  void firstConfirmationWeek_forFebruary2026IsFirstWeekOfMarch() {
    assertThat(CompletedCandleSelector.firstConfirmationWeekEnd(LocalDate.of(2026, 2, 28)))
        .isEqualTo(LocalDate.of(2026, 3, 8));
  }

  @Test
  void weeklyConfirms_acceptsRisingWeekThatHoldsSupport() {
    assertThat(analyzer.weeklyConfirms(112, 101, 108, 104, 100)).isTrue();
  }

  @Test
  void weeklyConfirms_rejectsWhenWeekBreaksMonthlySupport() {
    assertThat(analyzer.weeklyConfirms(112, 98, 108, 104, 100)).isFalse();
  }

  @Test
  void confirmWeekly_marksFirstMarchWeekConfirmed() {
    StrategyEMatch match =
        StrategyEMatch.builder().symbol(SYMBOL).matched(true).supportPrice(100).build();
    LocalDate weekMonday = LocalDate.of(2026, 3, 2);
    List<StockOHLCV> weekly = weeklyCandles(weekMonday, 112, 101);
    when(stockOHLCVService.get(
            eq(SYMBOL), eq(TimeFrame.WEEKLY), eq(40), eq(LocalDate.of(2026, 3, 8))))
        .thenReturn(weekly);
    stubEma(weekly, 5, 108, 104, 100);

    wiredAnalyzer()
        .confirmWeekly(
            match, LocalDate.of(2026, 2, 28), MultiTimeframeStrategyConfig.builder().build());

    assertThat(match.getWeeklyStatus()).isEqualTo("CONFIRMED");
    assertThat(match.getWeeklyDate()).isEqualTo(weekMonday);
  }

  @Test
  void confirmWeekly_marksFirstMarchWeekRejectedWhenSupportBreaks() {
    StrategyEMatch match =
        StrategyEMatch.builder().symbol(SYMBOL).matched(true).supportPrice(100).build();
    LocalDate weekMonday = LocalDate.of(2026, 3, 2);
    List<StockOHLCV> weekly = weeklyCandles(weekMonday, 112, 97);
    when(stockOHLCVService.get(
            eq(SYMBOL), eq(TimeFrame.WEEKLY), eq(40), eq(LocalDate.of(2026, 3, 8))))
        .thenReturn(weekly);
    stubEma(weekly, 5, 108, 104, 100);

    wiredAnalyzer()
        .confirmWeekly(
            match, LocalDate.of(2026, 2, 28), MultiTimeframeStrategyConfig.builder().build());

    assertThat(match.getWeeklyStatus()).isEqualTo("REJECTED");
  }

  @Test
  void additionalSupport_acceptsFallingStopped() {
    List<StockOHLCV> candles = monthlyCandles(1_000L, 1_000L, 1_000L);
    candles.get(0).setLow(BigDecimal.valueOf(96));
    candles.get(0).setClose(BigDecimal.valueOf(110));
    candles.get(1).setLow(BigDecimal.valueOf(95));
    candles.get(1).setClose(BigDecimal.valueOf(97));
    candles.get(2).setLow(BigDecimal.valueOf(98));

    assertThat(analyzer.fallingStopped(candles)).isTrue();
  }

  private StrategyEAnalyzer wiredAnalyzer() {
    return new StrategyEAnalyzer(
        stockOHLCVService,
        technicalAnalysisService,
        new MonthlyTurnoverFilter(technicalAnalysisService),
        new ResistanceService());
  }

  private StrategyEMatch evaluateWithVolume(long currentVolume, long previousVolume) {
    return evaluateWithVolumes(currentVolume, previousVolume, previousVolume);
  }

  private StrategyEMatch evaluateWithVolumes(
      long currentVolume, long previousVolume, long previousPreviousVolume) {
    StrategyEAnalyzer monthlyAnalyzer = wiredAnalyzer();
    List<StockOHLCV> candles =
        monthlyCandles(currentVolume, previousVolume, previousPreviousVolume);
    when(stockOHLCVService.get(eq(SYMBOL), eq(TimeFrame.MONTHLY), anyInt(), eq(SIGNAL_DATE)))
        .thenReturn(candles);
    stubEma(candles, 5, 105, 98, 101);
    stubEma(candles, 20, 110, 108);
    stubEma(candles, 50, 50, 50);
    doReturn(List.of())
        .when(technicalAnalysisService)
        .calculatePriceSMA(eq(SYMBOL), eq(candles), anyInt());
    return monthlyAnalyzer.evaluate(
        SYMBOL, SIGNAL_DATE, MultiTimeframeStrategyConfig.builder().build());
  }

  private void stubEma(List<StockOHLCV> candles, int period, double... values) {
    List<TechnicalIndicator<Double>> indicators = new ArrayList<>();
    for (double value : values) {
      indicators.add(ema(value));
    }
    doReturn(indicators)
        .when(technicalAnalysisService)
        .calculateEMA(eq(SYMBOL), eq(candles), eq(period));
  }

  private static List<StockOHLCV> weeklyCandles(LocalDate weekMonday, double close, double low) {
    List<StockOHLCV> candles = new ArrayList<>();
    candles.add(candle(weekMonday, 105, 114, low, close, 1_000L));
    for (int i = 1; i < 6; i++) {
      candles.add(candle(weekMonday.minusWeeks(i), 100, 106, 98, 102, 1_000L));
    }
    return candles;
  }

  private static List<StockOHLCV> monthlyCandles(long currentVolume, long previousVolume) {
    return monthlyCandles(currentVolume, previousVolume, previousVolume);
  }

  private static List<StockOHLCV> monthlyCandles(
      long currentVolume, long previousVolume, long previousPreviousVolume) {
    List<StockOHLCV> candles = new ArrayList<>();
    candles.add(candle(SIGNAL_DATE, 190, 212, 180, MONTHLY_CLOSE, currentVolume));
    candles.add(candle(SIGNAL_DATE.minusMonths(1), 99, 100, 95, 97, previousVolume));
    candles.add(candle(SIGNAL_DATE.minusMonths(2), 100, 102, 90, 99, previousPreviousVolume));
    for (int i = 3; i < 10; i++) {
      candles.add(
          candle(
              SIGNAL_DATE.minusMonths(i),
              150 + i,
              160 + i,
              140 + (i * 8),
              155 + i,
              previousVolume));
    }
    return candles;
  }

  private static TechnicalIndicator<Double> ema(double value) {
    TechnicalIndicator<Double> indicator = new TechnicalIndicator<>();
    indicator.setValue(value);
    return indicator;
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
}
