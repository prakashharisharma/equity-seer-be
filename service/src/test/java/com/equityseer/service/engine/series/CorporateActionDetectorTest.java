package com.equityseer.service.engine.series;

import static com.equityseer.service.engine.EngineTestData.candle;
import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.modal.engine.SuspectedCorporateAction;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class CorporateActionDetectorTest {

  @Test
  void flagsSplitLikeDropAndConsolidationLikeRise() {
    List<SuspectedCorporateAction> actions =
        CorporateActionDetector.detect(
            List.of(
                candle(LocalDate.of(2026, 1, 1), 100, 101, 99, 100, 1),
                candle(LocalDate.of(2026, 1, 2), 50, 51, 49, 50, 1),
                candle(LocalDate.of(2026, 1, 5), 50, 51, 49, 51, 1),
                candle(LocalDate.of(2026, 1, 6), 102, 104, 101, 103, 1)),
            0.60,
            1.80);

    assertThat(actions)
        .extracting(SuspectedCorporateAction::date)
        .containsExactly(LocalDate.of(2026, 1, 2), LocalDate.of(2026, 1, 6));
  }

  @Test
  void ignoresGapThatRecoversIntraday() {
    List<SuspectedCorporateAction> actions =
        CorporateActionDetector.detect(
            List.of(
                candle(LocalDate.of(2026, 1, 1), 100, 101, 99, 100, 1),
                candle(LocalDate.of(2026, 1, 2), 55, 95, 54, 90, 1)),
            0.60,
            1.80);

    assertThat(actions).isEmpty();
  }
}
