package com.equityseer.service.engine.indicator;

import static com.equityseer.service.engine.EngineTestData.candle;
import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.config.engine.IndicatorConfig;
import com.equityseer.type.engine.VolumeStrength;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class VolumeAnalysisServiceTest {

  private final VolumeAnalysisService service = new VolumeAnalysisService();

  @Test
  void onBalanceVolume_addsUpDaysSubtractsDownDaysAlignedNewestFirst() {
    List<Double> obv =
        service.onBalanceVolume(
            List.of(
                candle(LocalDate.of(2026, 1, 5), 0, 0, 0, 11, 400),
                candle(LocalDate.of(2026, 1, 2), 0, 0, 0, 11, 300),
                candle(LocalDate.of(2026, 1, 1), 0, 0, 0, 9, 200),
                candle(LocalDate.of(2025, 12, 31), 0, 0, 0, 10, 100)));

    assertThat(obv).containsExactly(100.0, 100.0, -200.0, 0.0);
  }

  @Test
  void volumeRatioAndClassification() {
    IndicatorConfig config = IndicatorConfig.defaults();

    assertThat(VolumeAnalysisService.volumeRatio(150, 100.0)).isEqualTo(1.5);
    assertThat(VolumeAnalysisService.volumeRatio(150, null)).isNull();
    assertThat(VolumeAnalysisService.classify(1.5, config)).isEqualTo(VolumeStrength.STRONG);
    assertThat(VolumeAnalysisService.classify(1.2, config)).isEqualTo(VolumeStrength.ACCEPTABLE);
    assertThat(VolumeAnalysisService.classify(1.0, config)).isEqualTo(VolumeStrength.NEUTRAL);
    assertThat(VolumeAnalysisService.classify(0.7, config)).isEqualTo(VolumeStrength.WEAK);
    assertThat(VolumeAnalysisService.classify(null, config)).isEqualTo(VolumeStrength.UNKNOWN);
    assertThat(VolumeAnalysisService.confirms(1.3, 1.2)).isTrue();
    assertThat(VolumeAnalysisService.confirms(null, 1.2)).isFalse();
  }
}
