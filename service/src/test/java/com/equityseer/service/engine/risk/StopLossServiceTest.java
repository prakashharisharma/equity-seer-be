package com.equityseer.service.engine.risk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.equityseer.config.engine.RiskConfig;
import com.equityseer.modal.engine.StopDecision;
import org.junit.jupiter.api.Test;

class StopLossServiceTest {

  private final StopLossService service = new StopLossService();
  private final RiskConfig config = RiskConfig.defaults();

  @Test
  void structuralStopSitsQuarterAtrBelowStructure() {
    StopDecision decision = service.initialStop(100, 94, 4, config);

    assertThat(decision.valid()).isTrue();
    assertThat(decision.stop()).isCloseTo(93.0, within(1e-9));
    assertThat(decision.method()).isEqualTo("structural");
    assertThat(decision.riskPerShare()).isCloseTo(7.0, within(1e-9));
  }

  @Test
  void distantStructureIsCappedAtThreeAtr() {
    StopDecision decision = service.initialStop(100, 80, 4, config);

    assertThat(decision.stop()).isCloseTo(88.0, within(1e-9));
    assertThat(decision.structuralStop()).isCloseTo(79.0, within(1e-9));
    assertThat(decision.method()).startsWith("capped");
  }

  @Test
  void tightStructureIsWidenedToOneAtr() {
    StopDecision decision = service.initialStop(100, 99.5, 4, config);

    assertThat(decision.stop()).isCloseTo(96.0, within(1e-9));
    assertThat(decision.method()).startsWith("widened");
  }

  @Test
  void rejectsInvalidStructureMissingAtrAndExcessiveRisk() {
    assertThat(service.initialStop(100, 101, 4, config).valid()).isFalse();
    assertThat(service.initialStop(100, 90, Double.NaN, config).valid()).isFalse();
    assertThat(service.initialStop(100, 70, 9, config).rejection()).contains("exceeds");
  }
}
