package com.equityseer.type.engine;

/** The constraint that determined (or blocked) a position size. */
public enum SizingLimit {
  RISK_PER_TRADE,
  AGGREGATE_RISK,
  POSITION_CAP,
  REGIME_ALLOCATION,
  SECTOR_CAP,
  CASH,
  MAX_POSITIONS,
  INVALID_STOP
}
