package com.equityseer.modal.engine;

import java.math.BigDecimal;
import java.time.LocalDate;

/** End-of-day portfolio value; holdings are marked at their latest close. */
public record EquityPoint(
    LocalDate date, BigDecimal equity, BigDecimal cash, BigDecimal invested, int openPositions) {}
