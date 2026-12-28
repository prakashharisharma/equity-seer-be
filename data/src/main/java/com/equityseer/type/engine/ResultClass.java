package com.equityseer.type.engine;

/**
 * A: every target met (CAGR, maximum drawdown, profit factor). B: a real edge below target, i.e.
 * profit factor of at least the B minimum and CAGR above the benchmark. C: anything else.
 */
public enum ResultClass {
  A,
  B,
  C
}
