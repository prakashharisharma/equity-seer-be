package com.equityseer.service.strategy.mtf;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.type.MarketRegime;
import java.util.List;
import org.springframework.stereotype.Component;

@Component("mtfMonthlyRegimeAnalyzer")
public class MonthlyRegimeAnalyzer {

  public RegimeResult analyze(TimeframeSnapshot snapshot, MultiTimeframeStrategyConfig config) {
    if (snapshot == null) {
      return RegimeResult.builder().regime(MarketRegime.SIDEWAYS).build();
    }
    double separation = snapshot.emaSeparationPercent();
    double slope = snapshot.emaSlopePercent();
    double adx = snapshot.getAdx();
    double lookbackHigh = previousHigh(snapshot.getNewestFirst(), config.getBreakoutLookback());
    boolean breakout = snapshot.close() > lookbackHigh && lookbackHigh > 0;
    MarketRegime regime = classify(snapshot, config, separation, slope, adx);
    return RegimeResult.builder()
        .regime(regime)
        .emaSeparationPercent(separation)
        .emaSlopePercent(slope)
        .adx(adx)
        .monthlyBreakout(breakout)
        .previousHighLookback(lookbackHigh)
        .build();
  }

  static double previousHigh(List<StockOHLCV> newestFirst, int lookback) {
    if (newestFirst == null || newestFirst.size() < 2) {
      return 0.0;
    }
    int end = Math.min(lookback + 1, newestFirst.size());
    double high = 0.0;
    for (int i = 1; i < end; i++) {
      high = Math.max(high, newestFirst.get(i).getHigh().doubleValue());
    }
    return high;
  }

  private static MarketRegime classify(
      TimeframeSnapshot snapshot,
      MultiTimeframeStrategyConfig config,
      double separation,
      double slope,
      double adx) {
    boolean emaBullish = snapshot.getEma5() > snapshot.getEma20();
    boolean emaBearish = snapshot.getEma5() < snapshot.getEma20();
    if (adx < config.getAdxVeryWeak() || separation < config.getSidewaysEmaSeparationPct()) {
      if (Math.abs(slope) <= config.getMinPositiveSlopePct()) {
        return MarketRegime.SIDEWAYS;
      }
    }
    if (emaBearish && slope <= 0) {
      return MarketRegime.BEARISH_TREND;
    }
    if (emaBullish && slope > config.getMinPositiveSlopePct() && adx > config.getAdxWeak()) {
      return MarketRegime.BULLISH_TREND;
    }
    if (adx < config.getAdxDeveloping() || separation < config.getWeakTrendEmaSeparationPct()) {
      return MarketRegime.DEVELOPING_TREND;
    }
    return emaBullish ? MarketRegime.BULLISH_TREND : MarketRegime.DEVELOPING_TREND;
  }
}
