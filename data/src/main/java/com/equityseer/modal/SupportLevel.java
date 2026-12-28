package com.equityseer.modal;

import java.time.LocalDate;
import java.util.List;

/**
 * Immutable horizontal support level detected from OHLCV candle lows.
 *
 * @param price support reference price, taken from the highest qualifying candle low
 * @param tolerance absolute price tolerance used to form the support zone
 * @param touchCount number of valid rejection touches in the selected touch group
 * @param touchDates chronological dates of those touches
 */
public record SupportLevel(
    double price, double tolerance, int touchCount, List<LocalDate> touchDates) {

  public SupportLevel {
    touchDates = touchDates == null ? List.of() : List.copyOf(touchDates);
  }
}
