package com.equityseer.service.engine.signal;

import com.equityseer.modal.engine.PriceZone;
import com.equityseer.type.engine.EntryStrategy;
import java.util.List;

/**
 * A strategy's raw entry before stop, reward/risk and scoring.
 *
 * @param structuralLevel price whose loss invalidates the setup; the stop is placed below it
 * @param quality strategy-specific setup rating from 0 to 1
 * @param triggerZone zone the setup is built on, or null
 */
public record EntryCandidate(
    EntryStrategy strategy,
    double structuralLevel,
    double quality,
    PriceZone triggerZone,
    List<String> reasons) {

  public EntryCandidate {
    reasons = reasons == null ? List.of() : List.copyOf(reasons);
  }
}
