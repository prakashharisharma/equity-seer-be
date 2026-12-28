package com.equityseer.modal.engine;

/**
 * Initial stop for a long entry at {@code referencePrice}.
 *
 * @param structuralStop structure level minus the ATR buffer
 * @param stop final stop after the ATR and percentage limits; NaN when rejected
 * @param rejection why no valid stop exists, or null
 */
public record StopDecision(
    double referencePrice,
    double structuralLevel,
    double structuralStop,
    double atr,
    double stop,
    String method,
    String rejection) {

  public boolean valid() {
    return rejection == null;
  }

  public double riskPerShare() {
    return referencePrice - stop;
  }

  public static StopDecision rejected(
      double referencePrice, double structuralLevel, double atr, String rejection) {
    return new StopDecision(
        referencePrice, structuralLevel, Double.NaN, atr, Double.NaN, null, rejection);
  }
}
