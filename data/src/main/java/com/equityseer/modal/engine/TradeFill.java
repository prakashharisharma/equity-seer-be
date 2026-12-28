package com.equityseer.modal.engine;

import com.equityseer.type.engine.ExitReason;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One executed order of a trade.
 *
 * @param price fill price after slippage
 * @param reason exit reason for sells, null for the entry
 */
public record TradeFill(
    LocalDate date,
    boolean buy,
    BigDecimal price,
    long quantity,
    BigDecimal costs,
    ExitReason reason,
    boolean gapped) {}
