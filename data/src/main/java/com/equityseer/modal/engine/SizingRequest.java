package com.equityseer.modal.engine;

import java.math.BigDecimal;

/**
 * Portfolio state needed to size one new long position.
 *
 * @param openRisk sum over open positions of quantity x (entry - current stop), floored at zero
 * @param maxInvestedAllocation regime cap on invested value as a fraction of equity
 * @param sectorValue current value held in the candidate's sector; ignored unless the cap is on
 */
public record SizingRequest(
    BigDecimal equity,
    BigDecimal cash,
    BigDecimal entryPrice,
    BigDecimal stopPrice,
    BigDecimal openRisk,
    BigDecimal investedValue,
    BigDecimal maxInvestedAllocation,
    BigDecimal sectorValue,
    int openPositions) {}
