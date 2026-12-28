package com.equityseer.modal.engine;

import com.equityseer.type.engine.EntryStrategy;
import java.time.LocalDate;

/**
 * Open long position as tracked by the exit rules.
 *
 * @param stop stop in force for the current week; only changed at weekly closes
 * @param targetPrice entry + partialBookingR x initial risk
 * @param highestWeeklyClose highest completed weekly close since entry, for the trailing stop
 */
public record PositionState(
    String symbol,
    EntryStrategy strategy,
    LocalDate entryDate,
    double entryPrice,
    double initialStop,
    double stop,
    double targetPrice,
    long initialQuantity,
    long quantity,
    boolean partialTaken,
    double highestWeeklyClose) {

  public double initialRiskPerShare() {
    return entryPrice - initialStop;
  }

  public boolean isOpen() {
    return quantity > 0;
  }

  public PositionState withStop(double newStop, double newHighestWeeklyClose) {
    return new PositionState(
        symbol,
        strategy,
        entryDate,
        entryPrice,
        initialStop,
        newStop,
        targetPrice,
        initialQuantity,
        quantity,
        partialTaken,
        newHighestWeeklyClose);
  }

  public PositionState afterSale(long soldQuantity, boolean partial) {
    return new PositionState(
        symbol,
        strategy,
        entryDate,
        entryPrice,
        initialStop,
        stop,
        targetPrice,
        initialQuantity,
        quantity - soldQuantity,
        partialTaken || partial,
        highestWeeklyClose);
  }
}
