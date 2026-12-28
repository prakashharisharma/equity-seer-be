package com.equityseer.modal.engine;

import com.equityseer.type.engine.EntryStrategy;
import com.equityseer.type.engine.ExitReason;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Completed long trade including partial exits.
 *
 * @param grossPnl sell proceeds minus purchase value, before charges
 * @param netPnl gross P&L minus all buy and sell charges
 * @param rMultiple net P&L divided by the initial risk (quantity x (entry - initial stop))
 * @param exitReason reason of the final sell
 */
public record ClosedTrade(
    String symbol,
    EntryStrategy strategy,
    LocalDate signalDate,
    double signalScore,
    LocalDate entryDate,
    LocalDate exitDate,
    BigDecimal entryPrice,
    BigDecimal initialStop,
    long quantity,
    BigDecimal grossPnl,
    BigDecimal costs,
    BigDecimal netPnl,
    double rMultiple,
    long holdingDays,
    ExitReason exitReason,
    List<TradeFill> fills) {

  public ClosedTrade {
    fills = fills == null ? List.of() : List.copyOf(fills);
  }

  public boolean winner() {
    return netPnl.signum() > 0;
  }
}
