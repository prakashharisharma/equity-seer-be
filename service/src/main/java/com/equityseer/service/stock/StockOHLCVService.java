package com.equityseer.service.stock;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.type.TimeFrame;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface StockOHLCVService {
  StockOHLCV save(StockOHLCV ohlcv);

  List<StockOHLCV> saveAll(List<StockOHLCV> ohlcvs);

  List<StockOHLCV> findBySymbolAndDateRange(String symbol, LocalDate start, LocalDate end);

  Optional<StockOHLCV> findBySymbolAndDate(String symbol, LocalDate date);

  Optional<StockOHLCV> findLatestBySymbol(String symbol);

  StockOHLCV upsert(StockOHLCV ohlcv);

  List<StockOHLCV> get(String symbol, TimeFrame timeframe, int countBack);

  List<StockOHLCV> get(String symbol, TimeFrame timeframe, int countBack, LocalDate upToDate);

  /**
   * Like {@link #get(String, TimeFrame, int, LocalDate)}, but daily candles are back-adjusted for
   * suspected splits, bonuses and consolidations before aggregation.
   */
  List<StockOHLCV> getAdjusted(
      String symbol, TimeFrame timeframe, int countBack, LocalDate upToDate);

  List<StockOHLCV> aggregate(List<StockOHLCV> dailyData, TimeFrame timeframe);
}
