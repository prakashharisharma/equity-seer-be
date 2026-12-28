package com.equityseer.service.engine.risk;

import com.equityseer.config.engine.RiskConfig;
import com.equityseer.modal.engine.StopDecision;
import org.springframework.stereotype.Service;

/**
 * Initial stop for a long entry. The stop sits a fraction of ATR below the structure level that
 * invalidates the setup, is raised to at most {@code maxStopAtr} ATR below the entry, and is
 * lowered to at least {@code minStopAtr} ATR below it so ordinary noise does not trigger it. Setups
 * whose stop would still be more than {@code maxStopPct} below the entry are rejected.
 */
@Service
public class StopLossService {

  public StopDecision initialStop(
      double referencePrice, double structuralLevel, double atr, RiskConfig config) {
    if (Double.isNaN(atr) || atr <= 0) {
      return StopDecision.rejected(referencePrice, structuralLevel, atr, "ATR unavailable");
    }
    if (structuralLevel >= referencePrice) {
      return StopDecision.rejected(
          referencePrice,
          structuralLevel,
          atr,
          String.format("structure %.2f not below entry %.2f", structuralLevel, referencePrice));
    }
    double structuralStop = structuralLevel - config.getStopBufferAtr() * atr;
    double stop = structuralStop;
    String method = "structural";
    double atrCap = referencePrice - config.getMaxStopAtr() * atr;
    if (stop < atrCap) {
      stop = atrCap;
      method = String.format("capped at %.1f ATR", config.getMaxStopAtr());
    }
    double minimumDistance = referencePrice - config.getMinStopAtr() * atr;
    if (stop > minimumDistance) {
      stop = minimumDistance;
      method = String.format("widened to %.1f ATR", config.getMinStopAtr());
    }
    double riskPct = (referencePrice - stop) / referencePrice * 100.0;
    if (stop <= 0 || riskPct > config.getMaxStopPct()) {
      return StopDecision.rejected(
          referencePrice,
          structuralLevel,
          atr,
          String.format("stop %.1f%% below entry exceeds %.1f%%", riskPct, config.getMaxStopPct()));
    }
    return new StopDecision(
        referencePrice, structuralLevel, structuralStop, atr, stop, method, null);
  }
}
