package com.equityseer;

import com.equityseer.entity.stock.Stock;
import com.equityseer.entity.trading.StrategyAMatch;
import com.equityseer.entity.trading.StrategySMatch;
import com.equityseer.service.StockService;
import com.equityseer.service.trading.MultiTimeframeTradingStrategy;
import com.equityseer.service.trading.StrategyWAnalyzer;
import com.equityseer.type.TimeFrame;
import com.equityseer.util.CompletedCandleSelector;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class AppRunner implements CommandLineRunner {

  private static final int SCAN_YEAR = 2026;
  private static final int SCAN_MONTH = Month.FEBRUARY.getValue();

  @Autowired private StockService stockService;

  @Autowired private MultiTimeframeTradingStrategy multiTimeframeTradingStrategy;

  @Override
  public void run(String... args) {
    // this.printStrategySMonth(SCAN_YEAR, SCAN_MONTH);
    this.printStrategyAMonth(SCAN_YEAR, SCAN_MONTH, TimeFrame.MONTHLY);
  }

  private void printStrategyAMonth(int year, int month, TimeFrame timeFrame) {
    YearMonth yearMonth = YearMonth.of(year, month);
    LocalDate asOf = yearMonth.atEndOfMonth();
    List<StrategyAMatch> matches = new ArrayList<>();
    for (Stock stock : scanUniverse()) {
      try {
        StrategyAMatch match =
            multiTimeframeTradingStrategy.evaluateStrategyA(stock.getSymbol(), asOf, timeFrame);
        if (multiTimeframeTradingStrategy.isStrategyAMatch(match)) {
          matches.add(match);
        }
      } catch (Exception e) {
        log.error("Error evaluating Strategy A for {}", stock.getSymbol(), e);
      }
    }
    System.out.printf(
        "%n=== STRATEGY A %s month %s (%d) ===%n", timeFrame, yearMonth, matches.size());
    for (StrategyAMatch match : matches) {
      System.out.printf(
          "%s : volSma10=%d close=%.2f gain=%.2f%% confirm=%s vol=%s prevVol=%s reclaim=%s"
              + " slope=%s supports=%s support=%.2f respects=%d%n",
          match.getSymbol(),
          match.getMonthlyVolumeSma10(),
          match.getClose(),
          match.getGainPct(),
          match.getConfirmation(),
          match.isCurrentVolumeAboveSma10(),
          match.isPrevVolumeAboveSma10(),
          match.isPrevEma5Reclaim(),
          match.isPrevEma5SlopeChange(),
          match.getSupports(),
          match.getSupportPrice(),
          match.getSupportRespects());
    }
  }

  private void printStrategySMonth(int year, int month) {
    YearMonth yearMonth = YearMonth.of(year, month);
    LocalDate weekEnd = yearMonth.atDay(1).with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
    LocalDate monthEnd = yearMonth.atEndOfMonth();
    List<Stock> universe = scanUniverse();
    Map<LocalDate, List<Stock>> liquidByMonth = new HashMap<>();
    Map<LocalDate, List<StrategySMatch>> results = new TreeMap<>();
    while (!weekEnd.isAfter(monthEnd)) {
      LocalDate currentWeekEnd = weekEnd;
      LocalDate completedMonth = CompletedCandleSelector.completedMonthlyEnd(currentWeekEnd);
      List<Stock> liquid =
          liquidByMonth.computeIfAbsent(
              completedMonth, ignored -> monthlyVolumeUniverse(currentWeekEnd, universe));
      results.put(currentWeekEnd, scanStrategySWeek(currentWeekEnd, liquid));
      weekEnd = weekEnd.plusWeeks(1);
    }
    printStrategySMonthResults(yearMonth, consolidateStrategySMatches(results));
  }

  private List<Stock> scanUniverse() {
    List<Stock> universe = new ArrayList<>();
    for (Stock stock : stockService.list()) {
      if (!StrategyWAnalyzer.etfLike(stock.getSymbol(), stock.getName())) {
        universe.add(stock);
      }
    }
    log.info("Scan universe kept {} stocks after ETF filter", universe.size());
    return universe;
  }

  private List<Stock> monthlyVolumeUniverse(LocalDate weekEnd, List<Stock> universe) {
    List<Stock> liquid = new ArrayList<>();
    for (Stock stock : universe) {
      if (multiTimeframeTradingStrategy.passesStrategySMonthlyVolume(stock.getSymbol(), weekEnd)) {
        liquid.add(stock);
      }
    }
    System.out.printf(
        "Strategy S monthly volume SMA10 > 10L kept %d of %d stocks for week ending %s%n",
        liquid.size(), universe.size(), weekEnd);
    return liquid;
  }

  private List<StrategySMatch> scanStrategySWeek(LocalDate weekEnd, List<Stock> universe) {
    List<StrategySMatch> matches = new ArrayList<>();
    for (Stock stock : universe) {
      try {
        var match = multiTimeframeTradingStrategy.evaluateStrategyS(stock.getSymbol(), weekEnd);
        if (multiTimeframeTradingStrategy.isStrategySMatch(match)) {
          matches.add(match);
        }
      } catch (Exception e) {
        log.error("Error evaluating Strategy S for {}", stock.getSymbol(), e);
      }
    }
    return matches;
  }

  private static Map<String, StrategySConsolidatedMatch> consolidateStrategySMatches(
      Map<LocalDate, List<StrategySMatch>> results) {
    Map<String, StrategySConsolidatedMatch> bySymbol = new TreeMap<>();
    for (Map.Entry<LocalDate, List<StrategySMatch>> week : results.entrySet()) {
      for (StrategySMatch match : week.getValue()) {
        bySymbol
            .computeIfAbsent(match.getSymbol(), ignored -> new StrategySConsolidatedMatch(match))
            .weekEnds
            .add(week.getKey());
      }
    }
    return bySymbol;
  }

  private void printStrategySMonthResults(
      YearMonth yearMonth, Map<String, StrategySConsolidatedMatch> results) {
    System.out.printf(
        "%n=== STRATEGY S month %s CONSOLIDATED (%d) ===%n", yearMonth, results.size());
    for (StrategySConsolidatedMatch match : results.values()) {
      System.out.printf(
          "%s : weeks=%s volSma10=%d support=%.2f respects=%d reclaim=%s slope=%s"
              + " breakout=%s post=true%n",
          match.first.getSymbol(),
          match.weekEnds,
          match.first.getMonthlyVolumeSma10(),
          match.first.getHorizontalSupport(),
          match.first.getHorizontalSupportRespects(),
          match.first.isEma5Reclaim(),
          match.first.isEma5SlopeChange(),
          match.first.isCloseAbovePrevWeekHigh());
    }
  }

  private static final class StrategySConsolidatedMatch {
    private final StrategySMatch first;
    private final List<LocalDate> weekEnds = new ArrayList<>();

    private StrategySConsolidatedMatch(StrategySMatch first) {
      this.first = first;
    }
  }
}
