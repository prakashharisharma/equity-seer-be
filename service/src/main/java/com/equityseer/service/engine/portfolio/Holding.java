package com.equityseer.service.engine.portfolio;

import com.equityseer.modal.engine.PositionState;
import com.equityseer.modal.engine.TradeFill;
import com.equityseer.modal.engine.TradeSignal;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Mutable bookkeeping for one open position during a simulation. */
final class Holding {

  final TradeSignal signal;
  final String sector;
  final List<TradeFill> fills = new ArrayList<>();
  PositionState state;
  BigDecimal lastClose;

  Holding(TradeSignal signal, String sector, PositionState state, BigDecimal lastClose) {
    this.signal = signal;
    this.sector = sector;
    this.state = state;
    this.lastClose = lastClose;
  }

  String symbol() {
    return state.symbol();
  }

  BigDecimal marketValue() {
    return lastClose.multiply(BigDecimal.valueOf(state.quantity()));
  }

  /** Quantity x (entry - stop), zero once the stop is at or above the entry. */
  BigDecimal openRisk() {
    double perShare = Math.max(0.0, state.entryPrice() - state.stop());
    return BigDecimal.valueOf(perShare).multiply(BigDecimal.valueOf(state.quantity()));
  }
}
