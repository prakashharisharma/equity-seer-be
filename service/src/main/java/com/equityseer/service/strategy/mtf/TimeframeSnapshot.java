package com.equityseer.service.strategy.mtf;

import com.equityseer.entity.stock.StockOHLCV;
import java.time.LocalDate;
import java.util.List;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class TimeframeSnapshot {
  private final StockOHLCV current;
  private final StockOHLCV previous;
  private final double ema5;
  private final double prevEma5;
  private final double ema10;
  private final double ema20;
  private final double prevEma20;
  private final double rsi;
  private final double adx;
  private final double atr;
  private final double volumeSma;
  private final List<StockOHLCV> newestFirst;

  public LocalDate date() {
    return current.getDate();
  }

  public double close() {
    return current.getClose().doubleValue();
  }

  public double open() {
    return current.getOpen().doubleValue();
  }

  public double prevClose() {
    return previous.getClose().doubleValue();
  }

  public double prevOpen() {
    return previous.getOpen().doubleValue();
  }

  public double emaSlopePercent() {
    return IndicatorMath.emaSlopePercent(ema5, prevEma5);
  }

  public double emaSeparationPercent() {
    return IndicatorMath.emaSeparationPercent(ema5, ema20, close());
  }

  public boolean isGreen() {
    return close() > open();
  }

  public boolean isRed() {
    return close() < open();
  }

  public boolean previousIsRed() {
    return prevClose() < prevOpen();
  }
}
