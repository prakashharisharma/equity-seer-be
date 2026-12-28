package com.equityseer.service.engine.risk;

import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.config.engine.RiskConfig;
import com.equityseer.modal.engine.SizingDecision;
import com.equityseer.modal.engine.SizingRequest;
import com.equityseer.type.engine.SizingLimit;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PositionSizingServiceTest {

  private static final BigDecimal EQUITY = new BigDecimal("1000000");

  private final PositionSizingService service = new PositionSizingService();
  private final RiskConfig config = RiskConfig.defaults();

  @Test
  void onePercentRiskSetsSizeByDefault() {
    SizingDecision decision = service.size(request("0", "0", "1.00", EQUITY, 0), config);

    assertThat(decision.quantity()).isEqualTo(1000);
    assertThat(decision.limitingFactor()).isEqualTo(SizingLimit.RISK_PER_TRADE);
    assertThat(decision.riskAmount()).isEqualByComparingTo("10000");
    assertThat(decision.positionValue()).isEqualByComparingTo("100000");
  }

  @Test
  void aggregateRiskRoomLimitsSize() {
    SizingDecision decision = service.size(request("45000", "0", "1.00", EQUITY, 3), config);

    assertThat(decision.quantity()).isEqualTo(500);
    assertThat(decision.limitingFactor()).isEqualTo(SizingLimit.AGGREGATE_RISK);
  }

  @Test
  void regimeAllocationLimitsSize() {
    SizingDecision decision = service.size(request("0", "50000", "0.10", EQUITY, 1), config);

    assertThat(decision.quantity()).isEqualTo(500);
    assertThat(decision.limitingFactor()).isEqualTo(SizingLimit.REGIME_ALLOCATION);
  }

  @Test
  void cashAfterCostBufferLimitsSize() {
    SizingDecision decision =
        service.size(request("0", "0", "1.00", new BigDecimal("50150"), 0), config);

    assertThat(decision.quantity()).isEqualTo(500);
    assertThat(decision.limitingFactor()).isEqualTo(SizingLimit.CASH);
  }

  @Test
  void sectorCapAppliesOnlyWhenEnabled() {
    SizingRequest heavySector =
        new SizingRequest(
            EQUITY,
            EQUITY,
            new BigDecimal("100"),
            new BigDecimal("90"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ONE,
            new BigDecimal("240000"),
            2);

    assertThat(service.size(heavySector, config).quantity()).isEqualTo(1000);
    SizingDecision capped =
        service.size(heavySector, config.toBuilder().sectorCapEnabled(true).build());
    assertThat(capped.quantity()).isEqualTo(100);
    assertThat(capped.limitingFactor()).isEqualTo(SizingLimit.SECTOR_CAP);
  }

  @Test
  void rejectsWhenFullOrStopInvalidOrNoRoom() {
    assertThat(service.size(request("0", "0", "1.00", EQUITY, 10), config).limitingFactor())
        .isEqualTo(SizingLimit.MAX_POSITIONS);
    assertThat(service.size(request("50000", "0", "1.00", EQUITY, 4), config).accepted()).isFalse();
    SizingRequest badStop =
        new SizingRequest(
            EQUITY,
            EQUITY,
            new BigDecimal("100"),
            new BigDecimal("100"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ONE,
            BigDecimal.ZERO,
            0);
    assertThat(service.size(badStop, config).limitingFactor()).isEqualTo(SizingLimit.INVALID_STOP);
  }

  /** Entry 100, stop 90 (risk 10 per share). */
  private static SizingRequest request(
      String openRisk, String invested, String allocation, BigDecimal cash, int positions) {
    return new SizingRequest(
        EQUITY,
        cash,
        new BigDecimal("100"),
        new BigDecimal("90"),
        new BigDecimal(openRisk),
        new BigDecimal(invested),
        new BigDecimal(allocation),
        BigDecimal.ZERO,
        positions);
  }
}
