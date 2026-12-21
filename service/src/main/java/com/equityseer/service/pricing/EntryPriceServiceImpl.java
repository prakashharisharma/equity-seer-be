package com.equityseer.service.pricing;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.service.technical.TechnicalAnalysisService;
import com.equityseer.type.TimeFrame;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class EntryPriceServiceImpl implements EntryPriceService {

  private static final int OHLCV_FETCH_COUNT = 50;
  private static final double LARGE_BODY_PCT = 30.0;

  private final StockOHLCVService stockOHLCVService;
  private final TechnicalAnalysisService technicalAnalysisService;

  @Override
  public double calculate(String symbol, TimeFrame timeframe, LocalDate date, double score) {
    List<StockOHLCV> data = stockOHLCVService.get(symbol, timeframe, OHLCV_FETCH_COUNT, date);
    if (data == null || data.isEmpty()) {
      log.warn("No data found for symbol: {} at date: {}", symbol, date);
      return 0.0;
    }

    StockOHLCV cur = data.getFirst();
    double open = cur.getOpen().doubleValue();
    double close = cur.getClose().doubleValue();
    double high = cur.getHigh().doubleValue();
    double low = cur.getLow().doubleValue();
    double midRange = (high + low) / 2.0;
    double midBody = (open + close) / 2.0;

    double entryPrice = resolveEntryPrice(symbol, data, open, close, midRange, midBody);
    return Math.round(entryPrice * 100.0) / 100.0;
  }

  private double resolveEntryPrice(
      String symbol,
      List<StockOHLCV> data,
      double open,
      double close,
      double midRange,
      double midBody) {
    if (openToClosePctChange(open, close) > LARGE_BODY_PCT) {
      return midBody * 0.98;
    }

    boolean hasPrevBars = data.size() >= 3;
    boolean prevRedPrev2Red = hasPrevBars && isRed(data.get(1)) && isRed(data.get(2));
    boolean prevGreenPrev2Green = hasPrevBars && isGreen(data.get(1)) && isGreen(data.get(2));

    if (prevRedPrev2Red) {
      double ema5 = currentEma5(symbol, data);
      if (ema5 > 0) {
        return ((ema5 + close) / 2.0) * 1.02;
      }
      return fallbackEntry(open, close, midRange);
    }

    if (prevGreenPrev2Green) {
      return midBody * 1.02;
    }

    return fallbackEntry(open, close, midRange);
  }

  private double fallbackEntry(double open, double close, double midRange) {
    if (close < open) {
      return close * 0.995;
    }
    if (close > open) {
      return midRange * 1.005;
    }
    return close;
  }

  private double openToClosePctChange(double open, double close) {
    if (open == 0) {
      return 0.0;
    }
    return Math.abs(close - open) / open * 100.0;
  }

  private double currentEma5(String symbol, List<StockOHLCV> data) {
    List<TechnicalIndicator<Double>> ema5 = technicalAnalysisService.calculateEMA(symbol, data, 5);
    if (ema5 == null || ema5.isEmpty()) {
      return 0.0;
    }
    return ema5.getFirst().getValue();
  }

  private boolean isRed(StockOHLCV candle) {
    return candle.getClose().doubleValue() < candle.getOpen().doubleValue();
  }

  private boolean isGreen(StockOHLCV candle) {
    return candle.getClose().doubleValue() > candle.getOpen().doubleValue();
  }
}
