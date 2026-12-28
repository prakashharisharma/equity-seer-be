package com.equityseer.modal.engine;

import com.equityseer.type.engine.SizingLimit;
import java.math.BigDecimal;
import java.util.List;

/**
 * Number of shares to buy and the constraint that set it. A quantity of zero means no entry.
 *
 * @param riskAmount quantity x (entry - stop)
 */
public record SizingDecision(
    long quantity,
    BigDecimal positionValue,
    BigDecimal riskAmount,
    SizingLimit limitingFactor,
    List<String> reasons) {

  public SizingDecision {
    reasons = reasons == null ? List.of() : List.copyOf(reasons);
  }

  public boolean accepted() {
    return quantity > 0;
  }
}
