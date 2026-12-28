package com.equityseer.modal;

/**
 * Result of the horizontal resistance filter.
 *
 * @param valid true when a resistance price exists, no invalidation fired, and respect count is at
 *     least 3
 * @param resistance horizontal resistance price, or 0 when no resistance could be drawn
 * @param respectCount number of candles that respected the resistance
 * @param reason empty when valid, otherwise why the resistance was rejected
 */
public record ResistanceFilterResult(
    boolean valid, double resistance, int respectCount, String reason) {

  public static ResistanceFilterResult invalid(double resistance, int respectCount, String reason) {
    return new ResistanceFilterResult(false, resistance, respectCount, reason);
  }

  public static ResistanceFilterResult valid(double resistance, int respectCount) {
    return new ResistanceFilterResult(true, resistance, respectCount, "");
  }
}
