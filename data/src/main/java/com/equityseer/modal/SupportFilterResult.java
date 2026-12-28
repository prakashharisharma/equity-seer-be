package com.equityseer.modal;

/**
 * Result of the two-candle support filter.
 *
 * @param valid true when a support price exists, no invalidation fired, and respect count is at
 *     least 3
 * @param support horizontal support price, or 0 when no support could be drawn
 * @param respectCount number of candles or reclaim pairs that respected the support
 * @param reason empty when valid, otherwise why the support was rejected
 * @param flipCount number of candles before the breakout that respected the same line as
 *     resistance; informational, does not affect validity
 */
public record SupportFilterResult(
    boolean valid, double support, int respectCount, String reason, int flipCount) {

  public static SupportFilterResult invalid(double support, int respectCount, String reason) {
    return new SupportFilterResult(false, support, respectCount, reason, 0);
  }

  public static SupportFilterResult valid(double support, int respectCount) {
    return new SupportFilterResult(true, support, respectCount, "", 0);
  }

  public SupportFilterResult withFlipCount(int flipCount) {
    return new SupportFilterResult(valid, support, respectCount, reason, flipCount);
  }
}
