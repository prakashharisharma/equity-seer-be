package com.equityseer.service.engine.risk;

import com.equityseer.config.engine.RiskConfig;
import com.equityseer.modal.engine.SizingDecision;
import com.equityseer.modal.engine.SizingRequest;
import com.equityseer.type.engine.SizingLimit;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Whole-share long position size: the smallest of the quantities allowed by risk per trade,
 * remaining aggregate risk, the per-position cap, the regime's invested-allocation cap, the sector
 * cap (when enabled) and available cash after a cost buffer.
 */
@Service
public class PositionSizingService {

  public SizingDecision size(SizingRequest request, RiskConfig config) {
    if (request.openPositions() >= config.getMaxPositions()) {
      return rejected(
          SizingLimit.MAX_POSITIONS,
          "already holding " + request.openPositions() + " of " + config.getMaxPositions());
    }
    BigDecimal entry = request.entryPrice();
    BigDecimal riskPerShare = entry.subtract(request.stopPrice());
    if (entry.signum() <= 0 || riskPerShare.signum() <= 0) {
      return rejected(SizingLimit.INVALID_STOP, "stop must be below a positive entry price");
    }
    Map<SizingLimit, BigDecimal> limits = limits(request, riskPerShare, config);
    SizingLimit binding = SizingLimit.RISK_PER_TRADE;
    for (Map.Entry<SizingLimit, BigDecimal> limit : limits.entrySet()) {
      if (limit.getValue().compareTo(limits.get(binding)) < 0) {
        binding = limit.getKey();
      }
    }
    long quantity = limits.get(binding).longValue();
    if (quantity <= 0) {
      return rejected(binding, binding + " leaves no room for a single share");
    }
    BigDecimal quantityValue = BigDecimal.valueOf(quantity);
    BigDecimal riskAmount = riskPerShare.multiply(quantityValue);
    return new SizingDecision(
        quantity,
        entry.multiply(quantityValue),
        riskAmount,
        binding,
        List.of(
            String.format(
                "%d shares, risk %s (%s per share), limited by %s",
                quantity,
                riskAmount.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                riskPerShare.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                binding)));
  }

  private static Map<SizingLimit, BigDecimal> limits(
      SizingRequest request, BigDecimal riskPerShare, RiskConfig config) {
    BigDecimal equity = request.equity();
    BigDecimal entry = request.entryPrice();
    Map<SizingLimit, BigDecimal> limits = new EnumMap<>(SizingLimit.class);
    limits.put(
        SizingLimit.RISK_PER_TRADE,
        shares(equity.multiply(config.getRiskPerTradePct()), riskPerShare));
    limits.put(
        SizingLimit.AGGREGATE_RISK,
        shares(
            equity.multiply(config.getMaxAggregateRiskPct()).subtract(orZero(request.openRisk())),
            riskPerShare));
    limits.put(
        SizingLimit.POSITION_CAP, shares(equity.multiply(config.getMaxPositionPct()), entry));
    limits.put(
        SizingLimit.REGIME_ALLOCATION,
        shares(
            equity
                .multiply(request.maxInvestedAllocation())
                .subtract(orZero(request.investedValue())),
            entry));
    if (config.isSectorCapEnabled()) {
      limits.put(
          SizingLimit.SECTOR_CAP,
          shares(
              equity.multiply(config.getMaxSectorPct()).subtract(orZero(request.sectorValue())),
              entry));
    }
    limits.put(
        SizingLimit.CASH,
        shares(
            orZero(request.cash()),
            entry.multiply(BigDecimal.ONE.add(config.getCashCostBufferPct()))));
    return limits;
  }

  private static BigDecimal shares(BigDecimal budget, BigDecimal perShare) {
    return budget.signum() <= 0 ? BigDecimal.ZERO : budget.divide(perShare, 0, RoundingMode.FLOOR);
  }

  private static BigDecimal orZero(BigDecimal value) {
    return value == null ? BigDecimal.ZERO : value;
  }

  private static SizingDecision rejected(SizingLimit limit, String reason) {
    return new SizingDecision(0, BigDecimal.ZERO, BigDecimal.ZERO, limit, List.of(reason));
  }
}
