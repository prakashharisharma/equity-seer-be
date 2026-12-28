package com.equityseer.modal;

import java.time.LocalDate;
import java.util.List;

/**
 * Immutable horizontal resistance level detected from OHLCV candle highs.
 *
 * @param price resistance reference price, taken from the lowest qualifying candle high
 * @param tolerance absolute price tolerance used to form the resistance zone
 * @param touchCount number of valid touches in the selected touch group
 * @param touchDates chronological dates of those touches
 */
public record ResistanceLevel(
    double price, double tolerance, int touchCount, List<LocalDate> touchDates) {

  public ResistanceLevel {
    touchDates = touchDates == null ? List.of() : List.copyOf(touchDates);
  }
}
