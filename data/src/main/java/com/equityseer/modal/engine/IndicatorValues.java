package com.equityseer.modal.engine;

import java.time.LocalDate;

/**
 * Indicator readings for one completed candle. EMA fields follow the configured fast/short/medium
 * /long/trend periods (5/10/20/50/200 by default); a null value means not enough history.
 */
public record IndicatorValues(
    LocalDate date,
    double open,
    double high,
    double low,
    double close,
    long volume,
    Double emaFast,
    Double emaShort,
    Double emaMedium,
    Double emaLong,
    Double emaTrend,
    Double adx,
    Double rsi,
    Double atr,
    Double volumeSma,
    Double obv) {

  public Double volumeRatio() {
    return volumeSma == null || volumeSma <= 0 ? null : volume / volumeSma;
  }

  public boolean bullishCandle() {
    return close > open;
  }

  public boolean bearishCandle() {
    return close < open;
  }
}
