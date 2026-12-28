package com.equityseer.service.engine.zone;

import static com.equityseer.service.engine.EngineTestData.candle;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.equityseer.config.engine.SupportResistanceConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.PriceZone;
import com.equityseer.type.TimeFrame;
import com.equityseer.type.engine.ZoneStatus;
import com.equityseer.type.engine.ZoneType;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SupportResistanceServiceTest {

  private static final LocalDate START = LocalDate.of(2025, 1, 6);
  private static final StockOHLCV REJECTION = candle(START, 101, 110, 100, 102, 5000);

  private final SupportResistanceService service = new SupportResistanceService();
  private final SupportResistanceConfig config = SupportResistanceConfig.defaults();

  @Test
  void threeRejectionsFormActiveResistance() {
    List<PriceZone> zones =
        resistance(weeks(30, Map.of(5, REJECTION, 12, REJECTION, 19, REJECTION)));

    assertThat(zones).hasSize(1);
    PriceZone zone = zones.get(0);
    assertThat(zone.midpoint()).isEqualTo(110.0);
    assertThat(zone.zoneLow()).isCloseTo(108.9, within(1e-9));
    assertThat(zone.zoneHigh()).isCloseTo(111.1, within(1e-9));
    assertThat(zone.rejectionCount()).isEqualTo(3);
    assertThat(zone.touchCount()).isEqualTo(3);
    assertThat(zone.status()).isEqualTo(ZoneStatus.ACTIVE);
    assertThat(zone.firstDetectedDate()).isEqualTo(week(12));
    assertThat(zone.lastTestedDate()).isEqualTo(week(19));
    assertThat(zone.strengthScore()).isBetween(0.0, 100.0);
  }

  @Test
  void closeAboveValidZoneInvalidatesIt() {
    StockOHLCV breakout = candle(START, 102, 113, 101, 112, 5000);
    List<PriceZone> zones =
        resistance(weeks(30, Map.of(5, REJECTION, 12, REJECTION, 19, REJECTION, 24, breakout)));

    PriceZone zone = zoneAt(zones, 110.0);
    assertThat(zone.status()).isEqualTo(ZoneStatus.INVALIDATED);
    assertThat(zone.invalidatedDate()).isEqualTo(week(24));
    assertThat(zone.isActive()).isFalse();
  }

  @Test
  void closeAboveBeforeValidationRestartsTheCount() {
    StockOHLCV breakout = candle(START, 102, 113, 101, 112, 5000);
    List<PriceZone> zones =
        resistance(weeks(30, Map.of(5, REJECTION, 7, REJECTION, 9, breakout, 19, REJECTION)));

    assertThat(zones).noneMatch(zone -> zone.contains(110.0));
  }

  @Test
  void highJustOutsideToleranceIsNotATouch() {
    StockOHLCV shortOfZone = candle(START, 101, 108.5, 100, 102, 5000);
    StockOHLCV insideZone = candle(START, 101, 109.0, 100, 102, 5000);

    PriceZone without = zoneAt(resistance(rejectionsWith(shortOfZone)), 110.0);
    PriceZone with = zoneAt(resistance(rejectionsWith(insideZone)), 110.0);

    assertThat(without.rejectionCount()).isEqualTo(3);
    assertThat(with.rejectionCount()).isEqualTo(4);
  }

  @Test
  void adjacentTouchingCandlesCountAsOneEvent() {
    List<PriceZone> zones =
        resistance(weeks(30, Map.of(5, REJECTION, 6, REJECTION, 12, REJECTION)));

    PriceZone zone = zoneAt(zones, 110.0);
    assertThat(zone.touchCount()).isEqualTo(3);
    assertThat(zone.rejectionCount()).isEqualTo(2);
  }

  @Test
  void twoTouchesCloseTogetherAreNotEnough() {
    List<PriceZone> zones = resistance(weeks(30, Map.of(5, REJECTION, 8, REJECTION)));

    assertThat(zones).noneMatch(zone -> zone.contains(110.0));
  }

  @Test
  void twoEventsNeedMoreThanTheWideSeparationGap() {
    assertThat(SupportResistanceService.isValid(events(0, 3), config)).isFalse();
    assertThat(SupportResistanceService.isValid(events(0, 4), config)).isTrue();
    assertThat(SupportResistanceService.isValid(events(0, 2, 4), config)).isTrue();
    assertThat(SupportResistanceService.isValid(events(0), config)).isFalse();
  }

  @Test
  void supportIsDetectedOnMirroredBars() {
    List<PriceZone> zones =
        service.findZones(
            weeks(30, Map.of(5, REJECTION, 12, REJECTION, 19, REJECTION)),
            TimeFrame.WEEKLY,
            ZoneType.SUPPORT,
            config);

    assertThat(zones).hasSize(1);
    PriceZone support = zones.get(0);
    assertThat(support.type()).isEqualTo(ZoneType.SUPPORT);
    assertThat(support.midpoint()).isEqualTo(98.0);
    assertThat(support.zoneLow()).isLessThan(98.0);
    assertThat(support.zoneHigh()).isGreaterThan(98.0);
    assertThat(support.rejectionCount()).isEqualTo(4);
  }

  @Test
  void clusterLevelsGroupsWithinTolerance() {
    assertThat(SupportResistanceService.clusterLevels(List.of(100.0, 100.5, 100.8, 110.0), 1.0))
        .containsExactly(100.5, 110.0);
  }

  @Test
  void mergeAcrossTimeframesKeepsHigherTimeframeAndLatestTest() {
    PriceZone weekly = zone(TimeFrame.WEEKLY, 99, 101, LocalDate.of(2026, 6, 1));
    PriceZone monthly = zone(TimeFrame.MONTHLY, 100, 102, LocalDate.of(2025, 6, 1));
    PriceZone elsewhere = zone(TimeFrame.WEEKLY, 120, 122, LocalDate.of(2026, 6, 1));

    List<PriceZone> merged =
        SupportResistanceService.mergeAcrossTimeframes(List.of(weekly, monthly, elsewhere), 1.0);

    assertThat(merged).hasSize(2);
    PriceZone survivor = zoneAt(merged, 101.0);
    assertThat(survivor.timeFrame()).isEqualTo(TimeFrame.MONTHLY);
    assertThat(survivor.lastTestedDate()).isEqualTo(LocalDate.of(2026, 6, 1));
  }

  @Test
  void nearestZonesAroundPrice() {
    PriceZone low = zone(TimeFrame.WEEKLY, 90, 92, null);
    PriceZone high = zone(TimeFrame.WEEKLY, 97, 99, null);

    assertThat(SupportResistanceService.nearestSupportBelow(List.of(low, high), 100))
        .contains(high);
    assertThat(SupportResistanceService.nearestSupportBelow(List.of(low, high), 91)).contains(low);
  }

  /** Rejections at 5, 12 and 19; {@code probe} at 17 is never a swing high because of 19. */
  private static List<StockOHLCV> rejectionsWith(StockOHLCV probe) {
    return weeks(30, Map.of(5, REJECTION, 12, REJECTION, 17, probe, 19, REJECTION));
  }

  private List<PriceZone> resistance(List<StockOHLCV> newestFirst) {
    return service.findZones(newestFirst, TimeFrame.WEEKLY, ZoneType.RESISTANCE, config);
  }

  /** Flat weekly bars (100/102/98/101) with overrides by chronological index, newest first. */
  private static List<StockOHLCV> weeks(int count, Map<Integer, StockOHLCV> overrides) {
    List<StockOHLCV> candles = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      StockOHLCV template = overrides.get(i);
      candles.add(
          template == null
              ? candle(week(i), 100, 102, 98, 101, 1000)
              : candle(
                  week(i),
                  template.getOpen().doubleValue(),
                  template.getHigh().doubleValue(),
                  template.getLow().doubleValue(),
                  template.getClose().doubleValue(),
                  template.getVolume()));
    }
    Collections.reverse(candles);
    return candles;
  }

  private static LocalDate week(int index) {
    return START.plusWeeks(index);
  }

  private static PriceZone zoneAt(List<PriceZone> zones, double price) {
    return zones.stream().filter(zone -> zone.contains(price)).findFirst().orElseThrow();
  }

  private static List<SupportResistanceService.Event> events(int... starts) {
    List<SupportResistanceService.Event> events = new ArrayList<>();
    for (int start : starts) {
      events.add(new SupportResistanceService.Event(start, start));
    }
    return events;
  }

  private static PriceZone zone(TimeFrame timeFrame, double low, double high, LocalDate tested) {
    return new PriceZone(
        ZoneType.SUPPORT,
        timeFrame,
        low,
        high,
        (low + high) / 2,
        3,
        3,
        50,
        null,
        tested,
        tested,
        ZoneStatus.ACTIVE,
        null);
  }
}
