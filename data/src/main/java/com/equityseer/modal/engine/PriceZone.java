package com.equityseer.modal.engine;

import com.equityseer.type.TimeFrame;
import com.equityseer.type.engine.ZoneStatus;
import com.equityseer.type.engine.ZoneType;
import java.time.LocalDate;

/**
 * Support or resistance zone.
 *
 * @param touchCount candles that touched the zone
 * @param rejectionCount independent rejection events (adjacent touching candles count once)
 * @param strengthScore weighted score in [0, 100]
 * @param firstDetectedDate date of the rejection event that made the zone valid
 * @param invalidatedDate first close beyond the zone after it became valid, or null if active
 */
public record PriceZone(
    ZoneType type,
    TimeFrame timeFrame,
    double zoneLow,
    double zoneHigh,
    double midpoint,
    int touchCount,
    int rejectionCount,
    double strengthScore,
    ZoneScore score,
    LocalDate firstDetectedDate,
    LocalDate lastTestedDate,
    ZoneStatus status,
    LocalDate invalidatedDate) {

  public boolean isActive() {
    return status == ZoneStatus.ACTIVE;
  }

  public boolean contains(double price) {
    return price >= zoneLow && price <= zoneHigh;
  }

  public PriceZone withBounds(double low, double high) {
    return new PriceZone(
        type,
        timeFrame,
        low,
        high,
        midpoint,
        touchCount,
        rejectionCount,
        strengthScore,
        score,
        firstDetectedDate,
        lastTestedDate,
        status,
        invalidatedDate);
  }

  public PriceZone withLastTestedDate(LocalDate date) {
    return new PriceZone(
        type,
        timeFrame,
        zoneLow,
        zoneHigh,
        midpoint,
        touchCount,
        rejectionCount,
        strengthScore,
        score,
        firstDetectedDate,
        date,
        status,
        invalidatedDate);
  }
}
