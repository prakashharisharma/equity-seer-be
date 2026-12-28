package com.equityseer.type;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum MovingAverage {
  EMA20(true, 20),
  EMA50(true, 50),
  SMA100(false, 100),
  SMA200(false, 200);

  private final boolean exponential;
  private final int period;
}
