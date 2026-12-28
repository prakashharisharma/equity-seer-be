package com.equityseer.service.engine.signal;

import com.equityseer.config.engine.EngineConfig;
import com.equityseer.config.engine.EntryConfig;
import com.equityseer.modal.engine.MultiTimeframeSnapshot;
import com.equityseer.type.engine.EntryStrategy;

/**
 * A long entry pattern on the latest completed weekly candle. Implementations may assume the
 * snapshot passed the signal gate: weekly and previous weekly values exist and the weekly ATR,
 * EMA20, EMA50, RSI and volume average are available.
 */
public interface WeeklyEntryStrategy {

  EntryStrategy type();

  boolean enabled(EntryConfig config);

  StrategyOutcome evaluate(MultiTimeframeSnapshot snapshot, EngineConfig config);
}
