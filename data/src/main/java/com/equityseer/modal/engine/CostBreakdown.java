package com.equityseer.modal.engine;

import java.math.BigDecimal;

/** Charges for one order, in rupees. */
public record CostBreakdown(
    BigDecimal tradeValue,
    BigDecimal brokerage,
    BigDecimal stt,
    BigDecimal exchangeCharges,
    BigDecimal sebiFee,
    BigDecimal stampDuty,
    BigDecimal gst,
    BigDecimal dpCharges,
    BigDecimal total) {}
