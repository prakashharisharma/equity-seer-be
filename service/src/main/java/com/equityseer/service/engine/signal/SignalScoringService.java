package com.equityseer.service.engine.signal;

import static com.equityseer.service.engine.signal.WeeklyCandleMetrics.clamp;

import com.equityseer.config.engine.EngineConfig;
import com.equityseer.config.engine.EntryConfig;
import com.equityseer.modal.engine.MultiTimeframeSnapshot;
import com.equityseer.modal.engine.RegimeAssessment;
import com.equityseer.modal.engine.RelativeStrength;
import com.equityseer.modal.engine.SignalScore;
import com.equityseer.modal.engine.TrendAssessment;
import com.equityseer.service.engine.indicator.VolumeAnalysisService;
import com.equityseer.type.engine.SetupStatus;
import com.equityseer.type.engine.TrendDirection;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Rates a signal out of 100 from six 0-1 components: trend alignment (yearly, quarterly, monthly
 * setup), setup quality, volume, relative strength, market regime and reward/risk.
 */
@Service
public class SignalScoringService {

  private static final double UNKNOWN = 0.5;
  private static final double RS_FLOOR = 0.9;
  private static final double RS_SPAN = 0.3;
  private static final double FULL_REWARD_RISK = 4.0;

  public SignalScore score(
      MultiTimeframeSnapshot snapshot,
      EntryCandidate candidate,
      RegimeAssessment regime,
      Double rewardToRisk,
      EngineConfig config) {
    double trend =
        (trendRating(snapshot.yearly())
                + trendRating(snapshot.quarterly())
                + (snapshot.setupStatus() == SetupStatus.ACTIVE ? 1.0 : 0.0))
            / 3.0;
    double setup = clamp(candidate.quality());
    double volume = volumeRating(snapshot.weekly().volumeRatio(), config);
    double relativeStrength = relativeStrengthRating(snapshot.relativeStrength());
    double regimeRating = regime == null ? UNKNOWN : regime.maxInvestedAllocation().doubleValue();
    double rewardRisk = rewardToRisk == null ? 1.0 : clamp(rewardToRisk / FULL_REWARD_RISK);
    EntryConfig entry = config.getEntry();
    double weights =
        entry.getTrendWeight()
            + entry.getSetupWeight()
            + entry.getVolumeWeight()
            + entry.getRelativeStrengthWeight()
            + entry.getRegimeWeight()
            + entry.getRewardRiskWeight();
    double weighted =
        entry.getTrendWeight() * trend
            + entry.getSetupWeight() * setup
            + entry.getVolumeWeight() * volume
            + entry.getRelativeStrengthWeight() * relativeStrength
            + entry.getRegimeWeight() * regimeRating
            + entry.getRewardRiskWeight() * rewardRisk;
    double total = weights <= 0 ? 0.0 : 100.0 * weighted / weights;
    String summary =
        String.format(
            "trend %.2f, setup %.2f, volume %.2f, relative strength %.2f, regime %.2f,"
                + " reward/risk %.2f",
            trend, setup, volume, relativeStrength, regimeRating, rewardRisk);
    return new SignalScore(
        trend, setup, volume, relativeStrength, regimeRating, rewardRisk, total, List.of(summary));
  }

  static double trendRating(TrendAssessment trend) {
    if (trend == null || !trend.sufficientData()) {
      return UNKNOWN;
    }
    if (trend.direction() == TrendDirection.BULLISH) {
      return 1.0;
    }
    return trend.direction() == TrendDirection.SIDEWAYS ? 0.25 : 0.0;
  }

  static double relativeStrengthRating(RelativeStrength relativeStrength) {
    if (relativeStrength == null || !relativeStrength.sufficientData()) {
      return UNKNOWN;
    }
    return clamp((relativeStrength.ratio() - RS_FLOOR) / RS_SPAN);
  }

  private static double volumeRating(Double ratio, EngineConfig config) {
    return switch (VolumeAnalysisService.classify(ratio, config.getIndicators())) {
      case STRONG -> 1.0;
      case ACCEPTABLE -> 0.75;
      case NEUTRAL -> 0.5;
      case WEAK -> 0.25;
      case UNKNOWN -> 0.0;
    };
  }
}
