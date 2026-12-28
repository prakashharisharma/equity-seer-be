package com.equityseer.modal;

/**
 * Result of the horizontal resistance filter.
 *
 * @param valid true when a resistance price exists, no invalidation fired, and respect count is at
 *     least 3
 * @param resistance horizontal resistance price, or 0 when no resistance could be drawn
 * @param respectCount number of candles that respected the resistance
 * @param reason empty when valid, otherwise why the resistance was rejected
 * @param flipCount number of candles before the breakdown that respected the same line as support;
 *     informational, does not affect validity
 */
public record ResistanceFilterResult(
    boolean valid, double resistance, int respectCount, String reason, int flipCount) {

  public static ResistanceFilterResult invalid(double resistance, int respectCount, String reason) {
    return new ResistanceFilterResult(false, resistance, respectCount, reason, 0);
  }

  public static ResistanceFilterResult valid(double resistance, int respectCount) {
    return new ResistanceFilterResult(true, resistance, respectCount, "", 0);
  }

  public ResistanceFilterResult withFlipCount(int flipCount) {
    return new ResistanceFilterResult(valid, resistance, respectCount, reason, flipCount);
  }
}
