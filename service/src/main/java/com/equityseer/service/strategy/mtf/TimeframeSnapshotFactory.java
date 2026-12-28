package com.equityseer.service.strategy.mtf;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.service.technical.TechnicalAnalysisService;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component("mtfTimeframeSnapshotFactory")
@RequiredArgsConstructor
public class TimeframeSnapshotFactory {

  private final TechnicalAnalysisService technicalAnalysisService;

  public Optional<TimeframeSnapshot> create(
      String symbol, List<StockOHLCV> data, MultiTimeframeStrategyConfig config) {
    if (data == null || data.size() < 2) {
      return Optional.empty();
    }
    List<TechnicalIndicator<Double>> ema5 =
        technicalAnalysisService.calculateEMA(symbol, data, config.getEmaFastPeriod());
    List<TechnicalIndicator<Double>> ema10 =
        technicalAnalysisService.calculateEMA(symbol, data, config.getEmaMidPeriod());
    List<TechnicalIndicator<Double>> ema20 =
        technicalAnalysisService.calculateEMA(symbol, data, config.getEmaSlowPeriod());
    if (ema5.size() < 2 || ema20.size() < 2) {
      return Optional.empty();
    }
    return Optional.of(buildSnapshot(symbol, data, config, ema5, ema10, ema20));
  }

  private TimeframeSnapshot buildSnapshot(
      String symbol,
      List<StockOHLCV> data,
      MultiTimeframeStrategyConfig config,
      List<TechnicalIndicator<Double>> ema5,
      List<TechnicalIndicator<Double>> ema10,
      List<TechnicalIndicator<Double>> ema20) {
    List<TechnicalIndicator<Double>> rsi =
        technicalAnalysisService.calculateRSI(symbol, data, config.getRsiPeriod());
    List<TechnicalIndicator<Double>> adx =
        technicalAnalysisService.calculateADX(symbol, data, config.getAdxPeriod());
    List<TechnicalIndicator<Double>> atr =
        technicalAnalysisService.calculateATR(symbol, data, config.getAtrPeriod());
    List<TechnicalIndicator<Long>> volumeSma =
        technicalAnalysisService.calculateVolumeSMA(symbol, data, config.getVolumeSmaPeriod());
    return TimeframeSnapshot.builder()
        .current(data.get(0))
        .previous(data.get(1))
        .ema5(valueAt(ema5, 0))
        .prevEma5(slopeLookback(ema5, config.getEmaSlopeLookback()))
        .ema10(valueAt(ema10, 0))
        .ema20(valueAt(ema20, 0))
        .prevEma20(valueAt(ema20, 1))
        .rsi(valueAt(rsi, 0))
        .adx(valueAt(adx, 0))
        .atr(valueAt(atr, 0))
        .volumeSma(longValueAt(volumeSma, 0))
        .newestFirst(data)
        .build();
  }

  private static double slopeLookback(List<TechnicalIndicator<Double>> values, int lookback) {
    int index = Math.max(1, lookback);
    if (values.size() <= index) {
      return valueAt(values, values.size() - 1);
    }
    return valueAt(values, index);
  }

  private static double valueAt(List<TechnicalIndicator<Double>> values, int index) {
    if (values == null || values.size() <= index || values.get(index).getValue() == null) {
      return 0.0;
    }
    return values.get(index).getValue();
  }

  private static double longValueAt(List<TechnicalIndicator<Long>> values, int index) {
    if (values == null || values.size() <= index || values.get(index).getValue() == null) {
      return 0.0;
    }
    return values.get(index).getValue().doubleValue();
  }
}
