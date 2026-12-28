package com.equityseer.service.engine.portfolio;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.IndicatorValues;
import com.equityseer.modal.engine.WeeklyDecision;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Market data and weekly decisions seen by the portfolio simulator. Implementations must only use
 * information available at the requested date.
 */
public interface SimulationMarket {

  /** Exchange trading days in [from, to], ascending. */
  List<LocalDate> tradingDays(LocalDate from, LocalDate to);

  Optional<StockOHLCV> session(String symbol, LocalDate date);

  /** Regime and ranked signals at the weekly close {@code asOf}; held symbols may be skipped. */
  WeeklyDecision weeklyDecision(LocalDate asOf, Set<String> heldSymbols);

  /** Indicator values of the weekly candle completed at {@code asOf}, if the symbol traded. */
  Optional<IndicatorValues> weeklyIndicators(String symbol, LocalDate asOf);

  default Optional<String> sector(String symbol) {
    return Optional.empty();
  }
}
