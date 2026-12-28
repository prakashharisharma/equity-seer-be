package com.equityseer.service.engine.signal;

import com.equityseer.config.engine.EngineConfig;
import com.equityseer.config.engine.TrendFilterConfig;
import com.equityseer.modal.engine.IndicatorValues;
import com.equityseer.modal.engine.MultiTimeframeSnapshot;
import com.equityseer.modal.engine.PriceZone;
import com.equityseer.modal.engine.RegimeAssessment;
import com.equityseer.modal.engine.SignalEvaluation;
import com.equityseer.modal.engine.SignalScore;
import com.equityseer.modal.engine.StopDecision;
import com.equityseer.modal.engine.TradeSignal;
import com.equityseer.service.engine.risk.StopLossService;
import com.equityseer.service.engine.zone.SupportResistanceService;
import com.equityseer.type.engine.SetupStatus;
import com.equityseer.type.engine.TradeDirection;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Turns a weekly multi-timeframe snapshot into long entry signals. A stock must pass the gate
 * (universe, yearly and quarterly trend, active monthly setup, weekly indicator history) before the
 * weekly strategies are tried; each triggered strategy then needs a valid stop and enough room to
 * the nearest resistance. Signals are returned best score first.
 */
@Service
@RequiredArgsConstructor
public class SignalService {

  private final List<WeeklyEntryStrategy> strategies;
  private final StopLossService stopLossService;
  private final SignalScoringService signalScoringService;

  public SignalEvaluation evaluate(
      MultiTimeframeSnapshot snapshot, RegimeAssessment regime, EngineConfig config) {
    List<String> blockers = gate(snapshot, config);
    if (!blockers.isEmpty()) {
      return new SignalEvaluation(snapshot.symbol(), snapshot.asOf(), List.of(), blockers);
    }
    List<TradeSignal> signals = new ArrayList<>();
    List<String> reasons = new ArrayList<>();
    for (WeeklyEntryStrategy strategy : strategies) {
      if (!strategy.enabled(config.getEntry())) {
        continue;
      }
      StrategyOutcome outcome = strategy.evaluate(snapshot, config);
      if (!outcome.triggered()) {
        reasons.add(strategy.type() + ": " + String.join("; ", outcome.reasons()));
        continue;
      }
      Built built = build(snapshot, outcome.candidate(), regime, config);
      if (built.signal() != null) {
        signals.add(built.signal());
      } else {
        reasons.add(strategy.type() + ": " + built.rejection());
      }
    }
    signals.sort(
        Comparator.comparingDouble((TradeSignal signal) -> signal.score().total()).reversed());
    return new SignalEvaluation(snapshot.symbol(), snapshot.asOf(), signals, reasons);
  }

  /** Reasons the stock cannot be traded this week; empty when it may be evaluated. */
  static List<String> gate(MultiTimeframeSnapshot snapshot, EngineConfig config) {
    List<String> blockers = new ArrayList<>();
    if (snapshot.universe() == null || !snapshot.universe().eligible()) {
      blockers.add(
          "not eligible: "
              + (snapshot.universe() == null ? "no data" : snapshot.universe().reasons()));
    }
    TrendFilterConfig trend = config.getTrend();
    boolean allowInsufficient = trend.isAllowInsufficientHistory();
    if (trend.isYearlyFilterEnabled() && !snapshot.yearly().permitsLong(allowInsufficient)) {
      blockers.add("yearly trend " + snapshot.yearly().direction());
    }
    if (trend.isQuarterlyFilterEnabled() && !snapshot.quarterly().permitsLong(allowInsufficient)) {
      blockers.add("quarterly trend " + snapshot.quarterly().direction());
    }
    if (config.getEntry().isRequireMonthlySetup() && snapshot.setupStatus() != SetupStatus.ACTIVE) {
      blockers.add(
          "monthly setup " + (snapshot.setupStatus() == null ? "absent" : snapshot.setupStatus()));
    }
    if (config.getEntry().isRequireRelativeStrength()
        && (snapshot.relativeStrength() == null || !snapshot.relativeStrength().outperforming())) {
      blockers.add("not outperforming the benchmark");
    }
    if (!weeklyReady(snapshot.weekly()) || snapshot.previousWeekly() == null) {
      blockers.add("weekly ATR/EMA20/EMA50/RSI/volume average need more history");
    }
    return blockers;
  }

  private Built build(
      MultiTimeframeSnapshot snapshot,
      EntryCandidate candidate,
      RegimeAssessment regime,
      EngineConfig config) {
    IndicatorValues week = snapshot.weekly();
    StopDecision stop =
        stopLossService.initialStop(
            week.close(), candidate.structuralLevel(), week.atr(), config.getRisk());
    if (!stop.valid()) {
      return Built.rejected(stop.rejection());
    }
    Optional<PriceZone> resistance =
        SupportResistanceService.nearestResistanceAbove(snapshot.zones(), week.close());
    Double rewardToRisk =
        resistance.map(zone -> (zone.zoneLow() - week.close()) / stop.riskPerShare()).orElse(null);
    if (rewardToRisk != null && rewardToRisk < config.getEntry().getMinRewardToRisk()) {
      return Built.rejected(
          String.format(
              "reward/risk %.2f to resistance at %.2f below %.2f",
              rewardToRisk, resistance.get().zoneLow(), config.getEntry().getMinRewardToRisk()));
    }
    double target = week.close() + config.getRisk().getPartialBookingR() * stop.riskPerShare();
    SignalScore score =
        signalScoringService.score(snapshot, candidate, regime, rewardToRisk, config);
    List<String> reasons = new ArrayList<>(candidate.reasons());
    reasons.add(
        String.format(
            "stop %.2f (%s, %.1f%% risk), %.1fR target %.2f",
            stop.stop(),
            stop.method(),
            stop.riskPerShare() / week.close() * 100,
            config.getRisk().getPartialBookingR(),
            target));
    reasons.addAll(score.reasons());
    return new Built(
        new TradeSignal(
            snapshot.symbol(),
            week.date(),
            snapshot.asOf(),
            candidate.strategy(),
            TradeDirection.LONG,
            week.close(),
            stop,
            target,
            candidate.triggerZone(),
            resistance.orElse(null),
            rewardToRisk,
            regime == null ? null : regime.regime(),
            score,
            reasons),
        null);
  }

  private static boolean weeklyReady(IndicatorValues week) {
    return week != null
        && week.atr() != null
        && week.emaMedium() != null
        && week.emaLong() != null
        && week.rsi() != null
        && week.volumeRatio() != null;
  }

  private record Built(TradeSignal signal, String rejection) {
    static Built rejected(String rejection) {
      return new Built(null, rejection);
    }
  }
}
