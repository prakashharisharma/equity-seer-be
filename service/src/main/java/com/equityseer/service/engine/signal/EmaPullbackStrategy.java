package com.equityseer.service.engine.signal;

import static com.equityseer.service.engine.signal.WeeklyCandleMetrics.average;
import static com.equityseer.service.engine.signal.WeeklyCandleMetrics.clamp;
import static com.equityseer.service.engine.signal.WeeklyCandleMetrics.closePosition;

import com.equityseer.config.engine.EngineConfig;
import com.equityseer.config.engine.EntryConfig;
import com.equityseer.modal.engine.IndicatorValues;
import com.equityseer.modal.engine.MultiTimeframeSnapshot;
import com.equityseer.type.engine.EntryStrategy;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Pullback to a rising weekly EMA20 in an uptrend (EMA20 above EMA50): the weekly low reaches EMA20
 * while a green candle closes back above it in the upper half of its range.
 */
@Component
public class EmaPullbackStrategy implements WeeklyEntryStrategy {

  private static final double FULL_TREND_SEPARATION = 0.10;

  @Override
  public EntryStrategy type() {
    return EntryStrategy.EMA_PULLBACK;
  }

  @Override
  public boolean enabled(EntryConfig config) {
    return config.isEmaPullbackEnabled();
  }

  @Override
  public StrategyOutcome evaluate(MultiTimeframeSnapshot snapshot, EngineConfig config) {
    IndicatorValues week = snapshot.weekly();
    IndicatorValues previous = snapshot.previousWeekly();
    if (previous.emaMedium() == null) {
      return StrategyOutcome.declined(type(), "previous weekly EMA20 unavailable");
    }
    EntryConfig entry = config.getEntry();
    double ema20 = week.emaMedium();
    double ema50 = week.emaLong();
    double closePosition = closePosition(week);
    List<String> failures = new ArrayList<>();
    if (ema20 <= ema50) {
      failures.add(String.format("EMA20 %.2f not above EMA50 %.2f", ema20, ema50));
    }
    if (ema20 <= previous.emaMedium()) {
      failures.add("EMA20 not rising");
    }
    if (week.low() > ema20 * (1 + entry.getPullbackTouchTolerancePct() / 100.0)) {
      failures.add(String.format("low %.2f did not reach EMA20 %.2f", week.low(), ema20));
    }
    if (week.close() <= ema20 || week.close() <= ema50) {
      failures.add("close not above EMA20 and EMA50");
    }
    if (!week.bullishCandle() || closePosition < entry.getPullbackMinClosePosition()) {
      failures.add(
          String.format("no bullish close (close at %.0f%% of range)", closePosition * 100));
    }
    if (week.rsi() < entry.getPullbackMinRsi() || week.rsi() > entry.getPullbackMaxRsi()) {
      failures.add(String.format("RSI %.1f outside pullback range", week.rsi()));
    }
    if (week.volumeRatio() < entry.getPullbackMinVolumeRatio()) {
      failures.add(String.format("volume ratio %.2f too weak", week.volumeRatio()));
    }
    if (!failures.isEmpty()) {
      return StrategyOutcome.declined(type(), failures);
    }
    List<String> reasons = new ArrayList<>();
    reasons.add(
        String.format(
            "low %.2f tested rising EMA20 %.2f (EMA50 %.2f), closed %.2f",
            week.low(), ema20, ema50, week.close()));
    reasons.add(String.format("RSI %.1f, volume %.2fx average", week.rsi(), week.volumeRatio()));
    double quality =
        average(
            closePosition,
            1.0 - clamp(Math.abs(week.low() - ema20) / week.atr()),
            clamp((ema20 - ema50) / (ema50 * FULL_TREND_SEPARATION)));
    return StrategyOutcome.triggered(
        new EntryCandidate(type(), week.low(), quality, null, reasons));
  }
}
