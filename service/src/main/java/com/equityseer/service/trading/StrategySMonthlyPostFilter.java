package com.equityseer.service.trading;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.service.technical.TechnicalAnalysisService;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Monthly post-filter for Strategy S, evaluated on the current month through the scan week.
 *
 * <p>The current month must be green and close above EMA5. Volume must be above SMA10, or SMA10
 * must be rising, or current volume times 1.5 must exceed the previous month volume. In the last 12
 * monthly candles, close must be above EMA5 at least twice and volume must be above SMA10 at least
 * twice.
 */
@Service
@RequiredArgsConstructor
public class StrategySMonthlyPostFilter {

  static final int EMA_PERIOD = 5;
  static final int VOLUME_SMA_PERIOD = 10;
  static final int LOOKBACK = 12;
  static final int MIN_HITS = 2;
  static final double VOLUME_EXPANSION = 1.5;

  private final TechnicalAnalysisService technicalAnalysisService;

  public Result evaluate(String symbol, List<StockOHLCV> monthly, LocalDate monthStart) {
    if (!ready(monthly, monthStart)) {
      return Result.failed();
    }
    List<TechnicalIndicator<Double>> ema5 =
        technicalAnalysisService.calculateEMA(symbol, monthly, EMA_PERIOD);
    List<TechnicalIndicator<Long>> volumeSma =
        technicalAnalysisService.calculateVolumeSMA(symbol, monthly, VOLUME_SMA_PERIOD);
    if (ema5 == null || volumeSma == null || volumeSma.size() < 2) {
      return Result.failed();
    }
    Map<String, Double> emaByDate = emaByDate(ema5);
    Map<String, Long> smaByDate = smaByDate(volumeSma);
    StockOHLCV current = monthly.get(0);
    StockOHLCV previous = monthly.get(1);
    boolean green = current.getClose().doubleValue() > current.getOpen().doubleValue();
    boolean closeAboveEma = closeAbove(current, emaByDate);
    boolean volumePassed = volumeRule(current, previous, volumeSma);
    int closeHits = countCloseAboveEma(monthly, emaByDate);
    int volumeHits = countVolumeAboveSma(monthly, smaByDate);
    boolean passed =
        green && closeAboveEma && volumePassed && closeHits >= MIN_HITS && volumeHits >= MIN_HITS;
    return new Result(passed, green, closeAboveEma, volumePassed, closeHits, volumeHits);
  }

  static boolean volumeRule(
      StockOHLCV current, StockOHLCV previous, List<TechnicalIndicator<Long>> volumeSma) {
    long volume = volumeOf(current);
    Long sma = volumeSma.get(0).getValue();
    Long prevSma = volumeSma.get(1).getValue();
    boolean aboveSma = sma != null && volume > sma;
    boolean smaRising = sma != null && prevSma != null && sma > prevSma;
    boolean expansion = volume * VOLUME_EXPANSION > volumeOf(previous);
    return aboveSma || smaRising || expansion;
  }

  private static int countCloseAboveEma(List<StockOHLCV> monthly, Map<String, Double> emaByDate) {
    int hits = 0;
    int limit = Math.min(LOOKBACK, monthly.size());
    for (int i = 0; i < limit; i++) {
      if (closeAbove(monthly.get(i), emaByDate)) {
        hits++;
      }
    }
    return hits;
  }

  private static int countVolumeAboveSma(List<StockOHLCV> monthly, Map<String, Long> smaByDate) {
    int hits = 0;
    int limit = Math.min(LOOKBACK, monthly.size());
    for (int i = 0; i < limit; i++) {
      StockOHLCV candle = monthly.get(i);
      Long sma = smaByDate.get(candle.getDate().toString());
      if (sma != null && volumeOf(candle) > sma) {
        hits++;
      }
    }
    return hits;
  }

  private static boolean closeAbove(StockOHLCV candle, Map<String, Double> emaByDate) {
    Double ema = emaByDate.get(candle.getDate().toString());
    return ema != null && candle.getClose().doubleValue() > ema;
  }

  private static boolean ready(List<StockOHLCV> monthly, LocalDate monthStart) {
    return monthly != null
        && monthly.size() >= LOOKBACK
        && monthStart.equals(monthly.get(0).getDate())
        && monthly.get(0).getOpen() != null
        && monthly.get(0).getClose() != null
        && monthly.get(1).getVolume() != null;
  }

  private static Map<String, Double> emaByDate(List<TechnicalIndicator<Double>> ema5) {
    Map<String, Double> values = new HashMap<>();
    for (TechnicalIndicator<Double> point : ema5) {
      if (point.getDate() != null && point.getValue() != null) {
        values.put(point.getDate(), point.getValue());
      }
    }
    return values;
  }

  private static Map<String, Long> smaByDate(List<TechnicalIndicator<Long>> volumeSma) {
    Map<String, Long> values = new HashMap<>();
    for (TechnicalIndicator<Long> point : volumeSma) {
      if (point.getDate() != null && point.getValue() != null) {
        values.put(point.getDate(), point.getValue());
      }
    }
    return values;
  }

  private static long volumeOf(StockOHLCV candle) {
    return candle.getVolume() == null ? 0L : candle.getVolume();
  }

  public record Result(
      boolean passed,
      boolean green,
      boolean closeAboveEma5,
      boolean volumePassed,
      int closeAboveEma5Count,
      int volumeAboveSma10Count) {

    static Result failed() {
      return new Result(false, false, false, false, 0, 0);
    }
  }
}
