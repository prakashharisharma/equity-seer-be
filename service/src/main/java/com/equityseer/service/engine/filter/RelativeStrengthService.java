package com.equityseer.service.engine.filter;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.RelativeStrength;
import com.equityseer.service.engine.series.PointInTimeSeries;
import com.equityseer.type.TimeFrame;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;

/** Stock return against the benchmark over the same completed weekly candles. */
@Service
public class RelativeStrengthService {

  public RelativeStrength calculate(
      PointInTimeSeries stock, PointInTimeSeries benchmark, LocalDate asOf, int lookbackWeeks) {
    String benchmarkSymbol = benchmark == null ? null : benchmark.symbol();
    if (benchmark == null || lookbackWeeks <= 0) {
      return RelativeStrength.insufficient(stock.symbol(), benchmarkSymbol, asOf, lookbackWeeks);
    }
    List<StockOHLCV> stockWeeks = stock.completed(TimeFrame.WEEKLY, asOf, lookbackWeeks + 1);
    List<StockOHLCV> benchmarkWeeks =
        benchmark.completed(TimeFrame.WEEKLY, asOf, lookbackWeeks + 1);
    if (stockWeeks.size() <= lookbackWeeks
        || benchmarkWeeks.size() <= lookbackWeeks
        || !sameWeeks(stockWeeks, benchmarkWeeks, lookbackWeeks)) {
      return RelativeStrength.insufficient(stock.symbol(), benchmarkSymbol, asOf, lookbackWeeks);
    }
    double stockReturn = periodReturn(stockWeeks, lookbackWeeks);
    double benchmarkReturn = periodReturn(benchmarkWeeks, lookbackWeeks);
    return new RelativeStrength(
        stock.symbol(),
        benchmarkSymbol,
        asOf,
        lookbackWeeks,
        true,
        stockReturn * 100.0,
        benchmarkReturn * 100.0,
        (1.0 + stockReturn) / (1.0 + benchmarkReturn));
  }

  private static boolean sameWeeks(List<StockOHLCV> left, List<StockOHLCV> right, int lookback) {
    return left.get(0).getDate().equals(right.get(0).getDate())
        && left.get(lookback).getDate().equals(right.get(lookback).getDate());
  }

  private static double periodReturn(List<StockOHLCV> weeksNewestFirst, int lookback) {
    double start = weeksNewestFirst.get(lookback).getClose().doubleValue();
    double end = weeksNewestFirst.get(0).getClose().doubleValue();
    return start <= 0 ? 0.0 : end / start - 1.0;
  }
}
