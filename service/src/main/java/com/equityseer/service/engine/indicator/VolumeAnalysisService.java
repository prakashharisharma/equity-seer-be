package com.equityseer.service.engine.indicator;

import com.equityseer.config.engine.IndicatorConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.type.engine.VolumeStrength;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class VolumeAnalysisService {

  /**
   * On-balance volume aligned with {@code candlesNewestFirst}; the oldest candle starts at zero, so
   * only changes in OBV are meaningful.
   */
  public List<Double> onBalanceVolume(List<StockOHLCV> candlesNewestFirst) {
    List<Double> chronological = new ArrayList<>();
    if (candlesNewestFirst == null || candlesNewestFirst.isEmpty()) {
      return chronological;
    }
    double obv = 0.0;
    double previousClose = Double.NaN;
    for (int i = candlesNewestFirst.size() - 1; i >= 0; i--) {
      StockOHLCV candle = candlesNewestFirst.get(i);
      double close = candle.getClose().doubleValue();
      if (!Double.isNaN(previousClose)) {
        if (close > previousClose) {
          obv += candle.getVolume();
        } else if (close < previousClose) {
          obv -= candle.getVolume();
        }
      }
      chronological.add(obv);
      previousClose = close;
    }
    Collections.reverse(chronological);
    return chronological;
  }

  public static Double volumeRatio(long volume, Double volumeSma) {
    return volumeSma == null || volumeSma <= 0 ? null : volume / volumeSma;
  }

  public static VolumeStrength classify(Double volumeRatio, IndicatorConfig config) {
    if (volumeRatio == null) {
      return VolumeStrength.UNKNOWN;
    }
    if (volumeRatio >= config.getVolumeStrongRatio()) {
      return VolumeStrength.STRONG;
    }
    if (volumeRatio >= config.getVolumeAcceptableRatio()) {
      return VolumeStrength.ACCEPTABLE;
    }
    if (volumeRatio < config.getVolumeWeakRatio()) {
      return VolumeStrength.WEAK;
    }
    return VolumeStrength.NEUTRAL;
  }

  public static boolean confirms(Double volumeRatio, double minRatio) {
    return volumeRatio != null && volumeRatio >= minRatio;
  }
}
