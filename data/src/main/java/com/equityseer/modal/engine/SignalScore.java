package com.equityseer.modal.engine;

import java.util.List;

/**
 * Signal score out of 100. Each component is a 0-1 rating that is multiplied by its configured
 * weight; {@code total} is the weighted sum scaled so that the weights add up to 100.
 */
public record SignalScore(
    double trend,
    double setup,
    double volume,
    double relativeStrength,
    double regime,
    double rewardRisk,
    double total,
    List<String> reasons) {

  public SignalScore {
    reasons = reasons == null ? List.of() : List.copyOf(reasons);
  }
}
