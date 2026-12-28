package com.equityseer.modal.engine;

import com.equityseer.type.TimeFrame;
import com.equityseer.type.engine.TrendDirection;
import java.time.LocalDate;
import java.util.List;

/**
 * Yearly or quarterly trend on the latest completed candle. {@code direction} already includes the
 * ADX filter when it is enabled, so a structurally bullish candle with weak ADX is SIDEWAYS.
 *
 * @param slowEmaPeriod EMA period actually compared with EMA5 (20, or 10 when falling back)
 */
public record TrendAssessment(
    TimeFrame timeFrame,
    LocalDate candleDate,
    boolean sufficientData,
    TrendDirection direction,
    boolean adxPassed,
    double close,
    Double emaFast,
    Double previousEmaFast,
    Double emaShort,
    Double emaMedium,
    Double emaLong,
    Double adx,
    int slowEmaPeriod,
    List<String> reasons) {

  public TrendAssessment {
    reasons = reasons == null ? List.of() : List.copyOf(reasons);
  }

  public static TrendAssessment insufficient(TimeFrame timeFrame, String reason) {
    return new TrendAssessment(
        timeFrame,
        null,
        false,
        TrendDirection.SIDEWAYS,
        false,
        0.0,
        null,
        null,
        null,
        null,
        null,
        null,
        0,
        List.of(reason));
  }

  public boolean bullish() {
    return sufficientData && direction == TrendDirection.BULLISH;
  }

  public boolean bearish() {
    return sufficientData && direction == TrendDirection.BEARISH;
  }

  /** Whether this filter lets a long entry through; insufficient history defers to the policy. */
  public boolean permitsLong(boolean allowInsufficientHistory) {
    return sufficientData ? bullish() : allowInsufficientHistory;
  }
}
