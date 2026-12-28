package com.equityseer.service.engine.signal;

import com.equityseer.type.engine.EntryStrategy;
import java.util.List;

/** Either an entry candidate or the reasons the strategy declined. */
public record StrategyOutcome(
    EntryStrategy strategy, EntryCandidate candidate, List<String> reasons) {

  public StrategyOutcome {
    reasons = reasons == null ? List.of() : List.copyOf(reasons);
  }

  public static StrategyOutcome declined(EntryStrategy strategy, List<String> reasons) {
    return new StrategyOutcome(strategy, null, reasons);
  }

  public static StrategyOutcome declined(EntryStrategy strategy, String reason) {
    return declined(strategy, List.of(reason));
  }

  public static StrategyOutcome triggered(EntryCandidate candidate) {
    return new StrategyOutcome(candidate.strategy(), candidate, candidate.reasons());
  }

  public boolean triggered() {
    return candidate != null;
  }
}
