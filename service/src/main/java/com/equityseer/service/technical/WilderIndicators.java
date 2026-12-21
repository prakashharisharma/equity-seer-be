package com.equityseer.service.technical;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.TechnicalIndicator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.experimental.UtilityClass;

@UtilityClass
public class WilderIndicators {

  private static final double HUNDRED = 100.0;

  public static List<TechnicalIndicator<Double>> calculateAtr(List<StockOHLCV> data, int period) {
    if (data == null || data.size() < period + 1) {
      return new ArrayList<>();
    }
    List<StockOHLCV> chronological = chronological(data);
    List<Double> atrs = wilderSmooth(trueRanges(chronological), period);
    return toNewestFirst(chronological, atrs, period - 1);
  }

  public static List<TechnicalIndicator<Double>> calculateAdx(List<StockOHLCV> data, int period) {
    if (data == null || data.size() < period * 2) {
      return new ArrayList<>();
    }
    List<StockOHLCV> chronological = chronological(data);
    AdxComponents components = directionalComponents(chronological);
    List<Double> smoothedTr = wilderSmooth(components.trueRange, period);
    List<Double> smoothedPlusDm = wilderSmooth(components.plusDm, period);
    List<Double> smoothedMinusDm = wilderSmooth(components.minusDm, period);
    List<Double> dxValues = dxSeries(smoothedTr, smoothedPlusDm, smoothedMinusDm);
    List<Double> adxValues = wilderSmooth(toArray(dxValues), period);
    return toNewestFirst(chronological, adxValues, period * 2 - 2);
  }

  private static List<StockOHLCV> chronological(List<StockOHLCV> data) {
    List<StockOHLCV> reversed = new ArrayList<>(data);
    Collections.reverse(reversed);
    return reversed;
  }

  private static double[] trueRanges(List<StockOHLCV> chronological) {
    double[] tr = new double[chronological.size()];
    tr[0] = range(chronological.get(0));
    for (int i = 1; i < chronological.size(); i++) {
      tr[i] = trueRange(chronological.get(i), chronological.get(i - 1));
    }
    return tr;
  }

  private static double range(StockOHLCV candle) {
    return candle.getHigh().doubleValue() - candle.getLow().doubleValue();
  }

  private static double trueRange(StockOHLCV current, StockOHLCV previous) {
    double high = current.getHigh().doubleValue();
    double low = current.getLow().doubleValue();
    double prevClose = previous.getClose().doubleValue();
    return Math.max(high - low, Math.max(Math.abs(high - prevClose), Math.abs(low - prevClose)));
  }

  private static List<Double> wilderSmooth(double[] values, int period) {
    List<Double> smoothed = new ArrayList<>();
    if (values.length < period) {
      return smoothed;
    }
    double sum = 0.0;
    for (int i = 0; i < period; i++) {
      sum += values[i];
    }
    double prev = sum / period;
    smoothed.add(prev);
    for (int i = period; i < values.length; i++) {
      prev = (prev * (period - 1) + values[i]) / period;
      smoothed.add(prev);
    }
    return smoothed;
  }

  private static AdxComponents directionalComponents(List<StockOHLCV> chronological) {
    int size = chronological.size();
    double[] tr = new double[size];
    double[] plusDm = new double[size];
    double[] minusDm = new double[size];
    tr[0] = range(chronological.get(0));
    fillDirectionalMoves(chronological, tr, plusDm, minusDm);
    return new AdxComponents(tr, plusDm, minusDm);
  }

  private static void fillDirectionalMoves(
      List<StockOHLCV> chronological, double[] tr, double[] plusDm, double[] minusDm) {
    for (int i = 1; i < chronological.size(); i++) {
      StockOHLCV cur = chronological.get(i);
      StockOHLCV prev = chronological.get(i - 1);
      tr[i] = trueRange(cur, prev);
      double upMove = cur.getHigh().doubleValue() - prev.getHigh().doubleValue();
      double downMove = prev.getLow().doubleValue() - cur.getLow().doubleValue();
      plusDm[i] = upMove > downMove && upMove > 0 ? upMove : 0.0;
      minusDm[i] = downMove > upMove && downMove > 0 ? downMove : 0.0;
    }
  }

  private static List<Double> dxSeries(
      List<Double> atr, List<Double> plusDm, List<Double> minusDm) {
    List<Double> dx = new ArrayList<>();
    int n = Math.min(atr.size(), Math.min(plusDm.size(), minusDm.size()));
    for (int i = 0; i < n; i++) {
      dx.add(dxValue(atr.get(i), plusDm.get(i), minusDm.get(i)));
    }
    return dx;
  }

  private static double dxValue(double atr, double plusDm, double minusDm) {
    if (atr <= 0) {
      return 0.0;
    }
    double plusDi = HUNDRED * (plusDm / atr);
    double minusDi = HUNDRED * (minusDm / atr);
    double diSum = plusDi + minusDi;
    if (diSum == 0) {
      return 0.0;
    }
    return HUNDRED * Math.abs(plusDi - minusDi) / diSum;
  }

  private static double[] toArray(List<Double> values) {
    double[] arr = new double[values.size()];
    for (int i = 0; i < values.size(); i++) {
      arr[i] = values.get(i);
    }
    return arr;
  }

  private static List<TechnicalIndicator<Double>> toNewestFirst(
      List<StockOHLCV> chronological, List<Double> values, int firstBarIndex) {
    List<TechnicalIndicator<Double>> result = new ArrayList<>();
    for (int i = 0; i < values.size(); i++) {
      int barIndex = firstBarIndex + i;
      if (barIndex >= chronological.size()) {
        break;
      }
      TechnicalIndicator<Double> indicator =
          TechnicalIndicator.fromStockOHLCV(chronological.get(barIndex));
      indicator.withValue(values.get(i));
      result.add(indicator);
    }
    Collections.reverse(result);
    return result;
  }

  private record AdxComponents(double[] trueRange, double[] plusDm, double[] minusDm) {}
}
