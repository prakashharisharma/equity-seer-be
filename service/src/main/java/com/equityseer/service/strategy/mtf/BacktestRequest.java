package com.equityseer.service.strategy.mtf;

import java.time.LocalDate;
import java.util.List;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder(toBuilder = true)
public class BacktestRequest {
  private final String experimentName;
  private final List<String> symbols;
  private final LocalDate from;
  private final LocalDate to;
  private final MultiTimeframeStrategyConfig config;

  @Builder.Default
  private final TransactionCostModel costs = TransactionCostModel.builder().build();

  private final String benchmarkSymbol;
}
