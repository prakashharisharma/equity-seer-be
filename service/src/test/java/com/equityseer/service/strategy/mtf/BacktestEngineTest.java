package com.equityseer.service.strategy.mtf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.type.MonthlyEntryStrategy;
import com.equityseer.type.TimeFrame;
import com.equityseer.type.TradingSignal;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BacktestEngineTest {

  @Mock private StockOHLCVService stockOHLCVService;
  @Mock private MultiTimeframeTradingStrategy tradingStrategy;
  @Mock private TimeframeSnapshotFactory snapshotFactory;

  private BacktestEngine engine;

  @BeforeEach
  void setUp() {
    engine =
        new BacktestEngine(
            stockOHLCVService,
            tradingStrategy,
            new MonthlyExitAnalyzer(),
            snapshotFactory,
            new RiskManagementService(),
            new BacktestPerformanceAnalyzer());
  }

  @Test
  void entersNextMonthOpen_andExitsIndependently() {
    LocalDate jan = LocalDate.of(2026, 1, 31);
    LocalDate feb = LocalDate.of(2026, 2, 28);
    LocalDate mar = LocalDate.of(2026, 3, 31);
    StockOHLCV janBar =
        OhlcvTestData.candle("TCS", LocalDate.of(2026, 1, 1), 100, 110, 95, 108, 1_000_000);
    StockOHLCV febBar =
        OhlcvTestData.candle("TCS", LocalDate.of(2026, 2, 1), 109, 120, 100, 115, 1_000_000);
    StockOHLCV marBar =
        OhlcvTestData.candle("TCS", LocalDate.of(2026, 3, 1), 114, 116, 90, 92, 1_000_000);

    when(stockOHLCVService.get(eq("TCS"), eq(TimeFrame.MONTHLY), anyInt(), eq(jan)))
        .thenReturn(List.of(janBar));
    when(stockOHLCVService.get(eq("TCS"), eq(TimeFrame.MONTHLY), anyInt(), eq(feb)))
        .thenReturn(List.of(febBar, janBar));
    when(stockOHLCVService.get(eq("TCS"), eq(TimeFrame.MONTHLY), anyInt(), eq(mar)))
        .thenReturn(List.of(marBar, febBar, janBar));
    when(stockOHLCVService.get(eq("NIFTY500"), eq(TimeFrame.MONTHLY), anyInt(), any()))
        .thenReturn(List.of(janBar));

    TimeframeSnapshot janSnap = snapshotFrom(janBar, janBar, 105, 100, 103, 102, 25, 5);
    TimeframeSnapshot febSnap = snapshotFrom(febBar, janBar, 108, 105, 104, 103, 25, 5);
    TimeframeSnapshot marSnap = snapshotFrom(marBar, febBar, 100, 108, 106, 104, 25, 5);
    when(snapshotFactory.create(eq("TCS"), any(), any()))
        .thenAnswer(
            invocation -> {
              List<StockOHLCV> data = invocation.getArgument(1);
              if (data.get(0).getDate().getMonthValue() == 1) {
                return Optional.of(janSnap);
              }
              if (data.get(0).getDate().getMonthValue() == 2) {
                return Optional.of(febSnap);
              }
              return Optional.of(marSnap);
            });

    when(tradingStrategy.evaluate(eq("TCS"), eq(jan), any())).thenReturn(buyEval(jan, janSnap));
    when(tradingStrategy.evaluate(eq("TCS"), eq(feb), any())).thenReturn(holdEval(feb));
    when(tradingStrategy.evaluate(eq("TCS"), eq(mar), any())).thenReturn(holdEval(mar));

    MultiTimeframeStrategyConfig config =
        MultiTimeframeStrategyConfig.builder()
            .honorInitialStop(false)
            .initialEquity(100_000)
            .build();
    BacktestResult result =
        engine.run(
            BacktestRequest.builder()
                .experimentName("entry-exit")
                .symbols(List.of("TCS"))
                .from(jan)
                .to(mar)
                .config(config)
                .build());

    assertThat(result.getTrades()).hasSize(1);
    ClosedTrade trade = result.getTrades().get(0);
    assertThat(trade.getEntryPrice()).isEqualTo(109.0);
    assertThat(trade.getEntryDate()).isEqualTo(LocalDate.of(2026, 2, 1));
    assertThat(trade.getExitPrice()).isEqualTo(92.0);
    assertThat(trade.getStrategies()).contains(MonthlyEntryStrategy.BULLISH_REVERSAL);
  }

  private static StrategyEvaluation buyEval(LocalDate date, TimeframeSnapshot monthly) {
    return StrategyEvaluation.builder()
        .symbol("TCS")
        .signalDate(date)
        .signal(TradingSignal.BUY)
        .yearlyBullish(true)
        .quarterlyBullish(true)
        .monthlyFilterPassed(true)
        .matchingStrategies(EnumSet.of(MonthlyEntryStrategy.BULLISH_REVERSAL))
        .monthly(monthly)
        .build();
  }

  private static StrategyEvaluation holdEval(LocalDate date) {
    return StrategyEvaluation.builder()
        .symbol("TCS")
        .signalDate(date)
        .signal(TradingSignal.HOLD)
        .matchingStrategies(EnumSet.noneOf(MonthlyEntryStrategy.class))
        .build();
  }

  private static TimeframeSnapshot snapshotFrom(
      StockOHLCV current,
      StockOHLCV previous,
      double ema5,
      double prevEma5,
      double ema20,
      double prevEma20,
      double adx,
      double atr) {
    return TimeframeSnapshot.builder()
        .current(current)
        .previous(previous)
        .ema5(ema5)
        .prevEma5(prevEma5)
        .ema20(ema20)
        .prevEma20(prevEma20)
        .adx(adx)
        .atr(atr)
        .newestFirst(List.of(current, previous))
        .build();
  }
}
