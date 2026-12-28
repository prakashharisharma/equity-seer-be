package com.equityseer.service.strategy.mtf;

import com.equityseer.type.MonthlyEntryStrategy;
import com.equityseer.type.MonthlyExitMethod;
import com.equityseer.type.MonthlyFilterMode;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import org.springframework.stereotype.Component;

@Component("mtfMultiTimeframeExperimentFactory")
public class MultiTimeframeExperimentFactory {

  public List<BacktestRequest> defaultEntryExperiments(
      List<String> symbols, LocalDate from, LocalDate to) {
    return List.of(
        request(
            "E1",
            symbols,
            from,
            to,
            EnumSet.of(MonthlyEntryStrategy.EMA_BULLISH_CROSSOVER),
            MonthlyFilterMode.NONE),
        request(
            "E2",
            symbols,
            from,
            to,
            EnumSet.of(MonthlyEntryStrategy.BULLISH_REVERSAL),
            MonthlyFilterMode.NONE),
        request(
            "E3",
            symbols,
            from,
            to,
            EnumSet.of(MonthlyEntryStrategy.BULLISH_CONTINUATION),
            MonthlyFilterMode.NONE),
        request(
            "E4",
            symbols,
            from,
            to,
            EnumSet.allOf(MonthlyEntryStrategy.class),
            MonthlyFilterMode.NONE),
        request(
            "E5",
            symbols,
            from,
            to,
            EnumSet.allOf(MonthlyEntryStrategy.class),
            MonthlyFilterMode.EMA_SLOPE),
        request(
            "E6",
            symbols,
            from,
            to,
            EnumSet.allOf(MonthlyEntryStrategy.class),
            MonthlyFilterMode.ADX),
        request(
            "E7",
            symbols,
            from,
            to,
            EnumSet.allOf(MonthlyEntryStrategy.class),
            MonthlyFilterMode.EMA_SLOPE_AND_ADX));
  }

  public List<BacktestRequest> exitExperiments(List<String> symbols, LocalDate from, LocalDate to) {
    return List.of(
        exitRequest("EXIT-A", symbols, from, to, MonthlyExitMethod.CLOSE_BELOW_EMA20),
        exitRequest("EXIT-B", symbols, from, to, MonthlyExitMethod.EMA5_CROSS_BELOW_EMA20),
        exitRequest("EXIT-C", symbols, from, to, MonthlyExitMethod.ATR_TRAILING_STOP));
  }

  private static BacktestRequest request(
      String name,
      List<String> symbols,
      LocalDate from,
      LocalDate to,
      EnumSet<MonthlyEntryStrategy> entries,
      MonthlyFilterMode filterMode) {
    MultiTimeframeStrategyConfig config =
        MultiTimeframeStrategyConfig.builder()
            .enabledEntries(entries)
            .monthlyFilterMode(filterMode)
            .build();
    return BacktestRequest.builder()
        .experimentName(name)
        .symbols(symbols)
        .from(from)
        .to(to)
        .config(config)
        .build();
  }

  private static BacktestRequest exitRequest(
      String name,
      List<String> symbols,
      LocalDate from,
      LocalDate to,
      MonthlyExitMethod exitMethod) {
    MultiTimeframeStrategyConfig config =
        MultiTimeframeStrategyConfig.builder()
            .enabledEntries(EnumSet.allOf(MonthlyEntryStrategy.class))
            .monthlyFilterMode(MonthlyFilterMode.NONE)
            .exitMethod(exitMethod)
            .build();
    return BacktestRequest.builder()
        .experimentName(name)
        .symbols(symbols)
        .from(from)
        .to(to)
        .config(config)
        .build();
  }
}
