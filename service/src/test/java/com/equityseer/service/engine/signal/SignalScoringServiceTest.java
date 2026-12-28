package com.equityseer.service.engine.signal;

import static com.equityseer.service.engine.EngineTestData.snapshot;
import static com.equityseer.service.engine.EngineTestData.trend;
import static com.equityseer.service.engine.EngineTestData.week;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.equityseer.config.engine.EngineConfig;
import com.equityseer.modal.engine.RegimeAssessment;
import com.equityseer.modal.engine.RelativeStrength;
import com.equityseer.modal.engine.SignalScore;
import com.equityseer.modal.engine.TrendAssessment;
import com.equityseer.type.TimeFrame;
import com.equityseer.type.engine.EntryStrategy;
import com.equityseer.type.engine.MarketRegime;
import com.equityseer.type.engine.TrendDirection;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class SignalScoringServiceTest {

  private static final LocalDate DATE = LocalDate.of(2026, 6, 15);

  private final SignalScoringService service = new SignalScoringService();

  @Test
  void perfectComponentsScoreHundred() {
    var snapshot =
        snapshot(
            week(DATE, 98, 104, 97, 103, 95.0, 90.0, 4, 60, 2.0),
            week(DATE.minusWeeks(1), 96, 99, 95, 97, 95.0, 90.0, 4, 55, 1.0),
            List.of());
    var candidate = new EntryCandidate(EntryStrategy.BREAKOUT, 98, 1.0, null, List.of());
    var regime =
        new RegimeAssessment(
            "NIFTYBEES",
            DATE,
            MarketRegime.STRONG_BULLISH,
            BigDecimal.ONE,
            TrendDirection.BULLISH,
            TrendDirection.BULLISH,
            TrendDirection.BULLISH,
            3,
            30.0,
            5.0,
            List.of());

    SignalScore score = service.score(snapshot, candidate, regime, null, EngineConfig.defaults());

    assertThat(score.total()).isCloseTo(100.0, within(1e-9));
    assertThat(score.reasons()).hasSize(1);
  }

  @Test
  void trendAndRelativeStrengthRatings() {
    assertThat(SignalScoringService.trendRating(trend(TimeFrame.YEARLY, TrendDirection.BULLISH)))
        .isEqualTo(1.0);
    assertThat(
            SignalScoringService.trendRating(TrendAssessment.insufficient(TimeFrame.YEARLY, "x")))
        .isEqualTo(0.5);
    assertThat(SignalScoringService.trendRating(trend(TimeFrame.YEARLY, TrendDirection.BEARISH)))
        .isEqualTo(0.0);
    assertThat(SignalScoringService.relativeStrengthRating(rs(1.2))).isCloseTo(1.0, within(1e-9));
    assertThat(SignalScoringService.relativeStrengthRating(rs(1.05))).isCloseTo(0.5, within(1e-9));
    assertThat(SignalScoringService.relativeStrengthRating(rs(0.8))).isEqualTo(0.0);
    assertThat(SignalScoringService.relativeStrengthRating(null)).isEqualTo(0.5);
  }

  private static RelativeStrength rs(double ratio) {
    return new RelativeStrength("TEST", "NIFTYBEES", DATE, 26, true, 0, 0, ratio);
  }
}
