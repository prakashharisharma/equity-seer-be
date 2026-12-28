package com.equityseer.service.trading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;

import com.equityseer.config.MultiTimeframeStrategyConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.entity.trading.MonthlyEntryResult;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.service.technical.TechnicalAnalysisService;
import com.equityseer.service.technical.TechnicalAnalysisServiceImpl;
import com.equityseer.type.MonthlyEntryStrategy;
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
class MonthlyEntryAnalyzerTurnoverTest {

  private static final String SYMBOL = "TCS";
  private static final LocalDate SIGNAL_DATE = LocalDate.of(2026, 1, 31);
  private static final long TEN_CRORE = 100_000_000L;
  private static final double MONTHLY_CLOSE = 200.0;
  private static final long SMA10_AT_TEN_CRORE_TURNOVER = TEN_CRORE / 200L;
  private static final MultiTimeframeStrategyConfig CONFIG =
      MultiTimeframeStrategyConfig.builder().build();

  @Mock private StockOHLCVService stockOHLCVService;

  @Spy
  private TechnicalAnalysisService technicalAnalysisService = new TechnicalAnalysisServiceImpl();

  @Test
  void strategyA_rejectsWhenMonthlyTurnoverIsBelowTenCrore() {
    MonthlyEntryResult result =
        analyzeMonthly(strategyACandles(SMA10_AT_TEN_CRORE_TURNOVER - 1), 190, 180, 185, 190);

    assertThat(result.isHasSufficientData()).isTrue();
    assertThat(result.isHasEntrySignal()).isFalse();
    assertThat(result.getTriggeredStrategies()).isEmpty();
  }

  @Test
  void strategyA_matchesWhenMonthlyTurnoverEqualsTenCrore() {
    MonthlyEntryResult result =
        analyzeMonthly(strategyACandles(SMA10_AT_TEN_CRORE_TURNOVER), 190, 180, 185, 190);

    assertThat(result.isHasEntrySignal()).isTrue();
    assertThat(result.getTriggeredStrategies())
        .contains(MonthlyEntryStrategy.EMA_BULLISH_CROSSOVER);
  }

  @Test
  void strategyB_matchesWhenMonthlyTurnoverEqualsTenCrore() {
    MonthlyEntryResult result =
        analyzeMonthly(strategyBCandles(SMA10_AT_TEN_CRORE_TURNOVER), 190, 185, 190, 185);

    assertThat(result.isHasEntrySignal()).isTrue();
    assertThat(result.getTriggeredStrategies()).contains(MonthlyEntryStrategy.BULLISH_REVERSAL);
  }

  @Test
  void strategyC_matchesWhenMonthlyTurnoverEqualsTenCrore() {
    MonthlyEntryResult result =
        analyzeMonthly(strategyCCandles(SMA10_AT_TEN_CRORE_TURNOVER), 190, 195, 185, 180);

    assertThat(result.isHasEntrySignal()).isTrue();
    assertThat(result.getTriggeredStrategies()).contains(MonthlyEntryStrategy.BULLISH_CONTINUATION);
  }

  @Test
  void strategiesAbc_rejectWhenMonthlyVolumeSma10CannotBeComputed() {
    List<StockOHLCV> candles = strategyACandles(SMA10_AT_TEN_CRORE_TURNOVER).subList(0, 9);
    MonthlyEntryResult result = analyzeMonthly(candles, 190, 180, 185, 190);

    assertThat(result.isHasSufficientData()).isTrue();
    assertThat(result.isHasEntrySignal()).isFalse();
  }

  @Test
  void strategyD_rejectsWhenMonthlyTurnoverIsBelowTenCrore() {
    MonthlyEntryResult result =
        analyzeStrategyD(strategyDCandles(SMA10_AT_TEN_CRORE_TURNOVER - 1), 190, 195);

    assertThat(result.isHasSufficientData()).isTrue();
    assertThat(result.isHasEntrySignal()).isFalse();
  }

  @Test
  void strategyD_matchesWhenMonthlyTurnoverEqualsTenCrore() {
    MonthlyEntryResult result =
        analyzeStrategyD(strategyDCandles(SMA10_AT_TEN_CRORE_TURNOVER), 190, 195);

    assertThat(result.isHasEntrySignal()).isTrue();
    assertThat(result.getTriggeredStrategies()).contains(MonthlyEntryStrategy.EMA5_RECLAIM);
  }

  @Test
  void strategyD_matchesWhenMonthlyTurnoverIsAboveTenCrore() {
    MonthlyEntryResult result =
        analyzeStrategyD(strategyDCandles(SMA10_AT_TEN_CRORE_TURNOVER + 1), 190, 195);

    assertThat(result.isHasEntrySignal()).isTrue();
    assertThat(result.getTriggeredStrategies()).contains(MonthlyEntryStrategy.EMA5_RECLAIM);
  }

  @Test
  void strategyD_rejectsWhenMonthlyVolumeSma10CannotBeComputed() {
    List<StockOHLCV> candles = strategyDCandles(SMA10_AT_TEN_CRORE_TURNOVER).subList(0, 9);
    MonthlyEntryResult result = analyzeStrategyD(candles, 190, 195);

    assertThat(result.isHasSufficientData()).isTrue();
    assertThat(result.isHasEntrySignal()).isFalse();
  }

  private MonthlyEntryResult analyzeMonthly(
      List<StockOHLCV> candles,
      double curEma5,
      double prevEma5,
      double curEma20,
      double prevEma20) {
    stubCandlesAndEmas(candles, curEma5, prevEma5, curEma20, prevEma20);
    return analyzer().analyzeMonthlyEntry(SYMBOL, SIGNAL_DATE, CONFIG);
  }

  private MonthlyEntryResult analyzeStrategyD(
      List<StockOHLCV> candles, double curEma5, double prevEma5) {
    stubCandlesAndEmas(candles, curEma5, prevEma5, 185, 180);
    return analyzer().analyzeStrategyD(SYMBOL, SIGNAL_DATE, CONFIG);
  }

  private MonthlyEntryAnalyzer analyzer() {
    return new MonthlyEntryAnalyzer(
        stockOHLCVService,
        technicalAnalysisService,
        new MonthlyTurnoverFilter(technicalAnalysisService));
  }

  private void stubCandlesAndEmas(
      List<StockOHLCV> candles,
      double curEma5,
      double prevEma5,
      double curEma20,
      double prevEma20) {
    when(stockOHLCVService.get(eq(SYMBOL), eq(TimeFrame.MONTHLY), anyInt(), eq(SIGNAL_DATE)))
        .thenReturn(candles);
    doReturn(List.of(ema(curEma5), ema(prevEma5)))
        .when(technicalAnalysisService)
        .calculateEMA(eq(SYMBOL), eq(candles), eq(CONFIG.getEma5Period()));
    doReturn(List.of(ema(curEma20), ema(prevEma20)))
        .when(technicalAnalysisService)
        .calculateEMA(eq(SYMBOL), eq(candles), eq(CONFIG.getEma20Period()));
    doReturn(List.of(ema(200), ema(195)))
        .when(technicalAnalysisService)
        .calculateEMA(eq(SYMBOL), eq(candles), eq(CONFIG.getEma50Period()));
  }

  private static List<StockOHLCV> strategyACandles(long volume) {
    return candles(
        volume,
        candle(SIGNAL_DATE, 199, 201, 198, MONTHLY_CLOSE, volume),
        candle(SIGNAL_DATE.minusMonths(1), 198, 200, 190, 195, volume));
  }

  private static List<StockOHLCV> strategyBCandles(long volume) {
    return candles(
        volume,
        candle(SIGNAL_DATE, 185, 201, 184, MONTHLY_CLOSE, volume),
        candle(SIGNAL_DATE.minusMonths(1), 210, 211, 179, 180, volume));
  }

  private static List<StockOHLCV> strategyCCandles(long volume) {
    return candles(
        volume,
        candle(SIGNAL_DATE, 190, 201, 189, MONTHLY_CLOSE, volume),
        candle(SIGNAL_DATE.minusMonths(1), 188, 192, 186, 190, volume));
  }

  private static List<StockOHLCV> strategyDCandles(long volume) {
    return candles(
        volume,
        candle(SIGNAL_DATE, 199, 201, 198, MONTHLY_CLOSE, volume),
        candle(SIGNAL_DATE.minusMonths(1), 195, 196, 188, 190, volume),
        candle(SIGNAL_DATE.minusMonths(2), 196, 200, 195, 198, volume));
  }

  private static List<StockOHLCV> candles(long volume, StockOHLCV... leading) {
    List<StockOHLCV> candles = new ArrayList<>(List.of(leading));
    for (int i = leading.length; i < 10; i++) {
      candles.add(candle(SIGNAL_DATE.minusMonths(i), 198, 200, 190, 195, volume));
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
