package com.equityseer.service.engine.indicator;

import com.equityseer.config.engine.IndicatorConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.modal.engine.IndicatorValues;
import com.equityseer.service.engine.series.PointInTimeSeries;
import com.equityseer.service.technical.TechnicalAnalysisService;
import com.equityseer.type.TimeFrame;
import com.equityseer.type.engine.TrendStrength;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Builds per-candle indicator bundles on top of {@link TechnicalAnalysisService}. */
@Service
@RequiredArgsConstructor
public class IndicatorSnapshotService {

  private final TechnicalAnalysisService technicalAnalysisService;
  private final VolumeAnalysisService volumeAnalysisService;

  /**
   * Full-history series for one timeframe of {@code series}, computed once per configuration. Read
   * it at completed candle dates only (see {@link PointInTimeSeries#allCandlesNewestFirst}).
   */
  public IndicatorSeries forSeries(
      PointInTimeSeries series, TimeFrame timeFrame, IndicatorConfig config) {
    String key = "indicators:" + timeFrame + ":" + config.hashCode();
    return series.cached(
        key, () -> calculate(series.symbol(), series.allCandlesNewestFirst(timeFrame), config));
  }

  /** Indicator values for each of {@code candlesNewestFirst}. */
  public IndicatorSeries calculate(
      String symbol, List<StockOHLCV> candlesNewestFirst, IndicatorConfig config) {
    if (candlesNewestFirst == null || candlesNewestFirst.isEmpty()) {
      return IndicatorSeries.empty();
    }
    Columns columns = columns(symbol, candlesNewestFirst, config);
    Map<LocalDate, IndicatorValues> values = new HashMap<>();
    for (int i = 0; i < candlesNewestFirst.size(); i++) {
      StockOHLCV candle = candlesNewestFirst.get(i);
      values.put(candle.getDate(), columns.valuesFor(candle, columns.obv().get(i)));
    }
    return new IndicatorSeries(values);
  }

  public static TrendStrength trendStrength(Double adx, IndicatorConfig config) {
    if (adx == null) {
      return TrendStrength.UNKNOWN;
    }
    if (adx > config.getAdxStrongThreshold()) {
      return TrendStrength.STRONG;
    }
    if (adx >= config.getAdxDevelopingThreshold()) {
      return TrendStrength.DEVELOPING;
    }
    return adx < config.getAdxWeakThreshold() ? TrendStrength.WEAK : TrendStrength.NEUTRAL;
  }

  private Columns columns(String symbol, List<StockOHLCV> candles, IndicatorConfig config) {
    return new Columns(
        ema(symbol, candles, config.getFastEmaPeriod()),
        ema(symbol, candles, config.getShortEmaPeriod()),
        ema(symbol, candles, config.getMediumEmaPeriod()),
        ema(symbol, candles, config.getLongEmaPeriod()),
        ema(symbol, candles, config.getTrendEmaPeriod()),
        byDate(technicalAnalysisService.calculateADX(symbol, candles, config.getAdxPeriod())),
        byDate(technicalAnalysisService.calculateRSI(symbol, candles, config.getRsiPeriod())),
        byDate(technicalAnalysisService.calculateATR(symbol, candles, config.getAtrPeriod())),
        longsByDate(
            technicalAnalysisService.calculateVolumeSMA(
                symbol, candles, config.getVolumeSmaPeriod())),
        volumeAnalysisService.onBalanceVolume(candles));
  }

  private Map<LocalDate, Double> ema(String symbol, List<StockOHLCV> candles, int period) {
    return byDate(technicalAnalysisService.calculateEMA(symbol, candles, period));
  }

  private static Map<LocalDate, Double> byDate(List<TechnicalIndicator<Double>> indicators) {
    Map<LocalDate, Double> values = new HashMap<>();
    if (indicators == null) {
      return values;
    }
    for (TechnicalIndicator<Double> indicator : indicators) {
      if (indicator.getValue() != null && indicator.getDate() != null) {
        values.put(LocalDate.parse(indicator.getDate()), indicator.getValue());
      }
    }
    return values;
  }

  private static Map<LocalDate, Double> longsByDate(List<TechnicalIndicator<Long>> indicators) {
    Map<LocalDate, Double> values = new HashMap<>();
    if (indicators == null) {
      return values;
    }
    for (TechnicalIndicator<Long> indicator : indicators) {
      if (indicator.getValue() != null && indicator.getDate() != null) {
        values.put(LocalDate.parse(indicator.getDate()), indicator.getValue().doubleValue());
      }
    }
    return values;
  }

  private record Columns(
      Map<LocalDate, Double> emaFast,
      Map<LocalDate, Double> emaShort,
      Map<LocalDate, Double> emaMedium,
      Map<LocalDate, Double> emaLong,
      Map<LocalDate, Double> emaTrend,
      Map<LocalDate, Double> adx,
      Map<LocalDate, Double> rsi,
      Map<LocalDate, Double> atr,
      Map<LocalDate, Double> volumeSma,
      List<Double> obv) {

    IndicatorValues valuesFor(StockOHLCV candle, Double obvValue) {
      LocalDate date = candle.getDate();
      return new IndicatorValues(
          date,
          candle.getOpen().doubleValue(),
          candle.getHigh().doubleValue(),
          candle.getLow().doubleValue(),
          candle.getClose().doubleValue(),
          candle.getVolume(),
          emaFast.get(date),
          emaShort.get(date),
          emaMedium.get(date),
          emaLong.get(date),
          emaTrend.get(date),
          adx.get(date),
          rsi.get(date),
          atr.get(date),
          volumeSma.get(date),
          obvValue);
    }
  }
}
