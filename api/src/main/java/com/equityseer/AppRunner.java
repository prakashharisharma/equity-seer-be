package com.equityseer;

import com.equityseer.config.MultiTimeframeStrategyConfig;
import com.equityseer.entity.stock.Stock;
import com.equityseer.entity.trading.MonthlyEntryResult;
import com.equityseer.entity.trading.QuarterlyTrendResult;
import com.equityseer.entity.trading.YearlyTrendResult;
import com.equityseer.service.StockService;
import com.equityseer.service.pricing.EntryPriceService;
import com.equityseer.service.pricing.StopLossService;
import com.equityseer.service.pricing.TargetService;
import com.equityseer.service.scanner.ScannerService;
import com.equityseer.service.scoring.ScoringService;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.service.trading.MultiTimeframeTradingStrategy;
import com.equityseer.service.validation.ValidationService;
import com.equityseer.type.MonthlyEntryStrategy;
import com.equityseer.util.CompletedCandleSelector;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class AppRunner implements CommandLineRunner {

  @Autowired private ScannerService scannerService;

  @Autowired private ScoringService scoringService;

  @Autowired private ValidationService validationService;

  @Autowired private EntryPriceService entryPriceService;

  @Autowired private StopLossService stopLossService;

  @Autowired private TargetService targetService;

  @Autowired private StockOHLCVService stockOHLCVService;

  @Autowired private StockService stockService;

  @Autowired private MultiTimeframeTradingStrategy multiTimeframeTradingStrategy;

  record WickData(double upperWickPct, double lowerWickPct) {}

  @Override
  public void run(String... args) throws Exception {
    this.printMultiTimeframeSignals();
  }

  private void printMultiTimeframeSignals() {
    int year = 2026;
    int month = Month.APRIL.getValue();

    LocalDate signalDate = YearMonth.of(year, month).atEndOfMonth();
    MultiTimeframeStrategyConfig config = MultiTimeframeStrategyConfig.builder().build();
    List<Stock> universe = stockService.list();

    log.info("Scanning {} stocks with modular filters on {}", universe.size(), signalDate);

    List<YearlyTrendResult> yearlyEligible = collectYearlyEligible(universe, signalDate, config);
    printYearlyEligible(signalDate, config, yearlyEligible);

    List<QuarterlyTrendResult> quarterlyEligible =
        collectQuarterlyEligible(yearlyEligible, signalDate, config);
    printQuarterlyEligible(signalDate, config, yearlyEligible.size(), quarterlyEligible);

    List<MonthlyEntryResult> monthlyMatches =
        collectMonthlyMatches(quarterlyEligible, signalDate, config);
    printMonthlyMatches(signalDate, quarterlyEligible.size(), monthlyMatches);
  }

  private List<YearlyTrendResult> collectYearlyEligible(
      List<Stock> universe, LocalDate signalDate, MultiTimeframeStrategyConfig config) {
    List<YearlyTrendResult> eligible = new ArrayList<>();
    for (Stock stock : universe) {
      try {
        YearlyTrendResult yearly =
            multiTimeframeTradingStrategy.evaluateYearly(stock.getSymbol(), signalDate, config);
        if (multiTimeframeTradingStrategy.isYearlyEligible(yearly)) {
          eligible.add(yearly);
        }
      } catch (Exception e) {
        log.error("Error evaluating yearly filter for {}", stock.getSymbol(), e);
      }
    }
    return eligible;
  }

  private List<QuarterlyTrendResult> collectQuarterlyEligible(
      List<YearlyTrendResult> yearlyEligible,
      LocalDate signalDate,
      MultiTimeframeStrategyConfig config) {
    List<QuarterlyTrendResult> eligible = new ArrayList<>();
    for (YearlyTrendResult yearly : yearlyEligible) {
      try {
        QuarterlyTrendResult quarterly =
            multiTimeframeTradingStrategy.evaluateQuarterly(yearly.getSymbol(), signalDate, config);
        if (multiTimeframeTradingStrategy.isQuarterlyEligible(quarterly)) {
          eligible.add(quarterly);
        }
      } catch (Exception e) {
        log.error("Error evaluating quarterly filter for {}", yearly.getSymbol(), e);
      }
    }
    return eligible;
  }

  private List<MonthlyEntryResult> collectMonthlyMatches(
      List<QuarterlyTrendResult> quarterlyEligible,
      LocalDate signalDate,
      MultiTimeframeStrategyConfig config) {
    List<MonthlyEntryResult> matches = new ArrayList<>();
    for (QuarterlyTrendResult quarterly : quarterlyEligible) {
      try {
        MonthlyEntryResult entry =
            multiTimeframeTradingStrategy.evaluateMonthly(
                quarterly.getSymbol(), signalDate, config);
        if (multiTimeframeTradingStrategy.hasMonthlyEntrySignal(entry)) {
          matches.add(entry);
        }
      } catch (Exception e) {
        log.error("Error evaluating monthly strategies for {}", quarterly.getSymbol(), e);
      }
    }
    return matches;
  }

  private void printYearlyEligible(
      LocalDate signalDate,
      MultiTimeframeStrategyConfig config,
      List<YearlyTrendResult> yearlyEligible) {
    LocalDate yearlyAsOf =
        CompletedCandleSelector.completedYearlyEnd(
            signalDate, config.isUseRunningHigherTimeframes());
    System.out.printf(
        "%n=== YEARLY ELIGIBLE (%d) as of %s ===%n", yearlyEligible.size(), yearlyAsOf);
    for (YearlyTrendResult yearly : yearlyEligible) {
      System.out.printf(
          "%s : year=%s close=%.2f EMA5=%.2f EMA20=%.2f slope=%.2f%%%n",
          yearly.getSymbol(),
          yearly.getYear(),
          yearly.getClose(),
          yearly.getCurrentEma5(),
          yearly.getCurrentEma20(),
          yearly.getEmaSlope());
    }
  }

  private void printQuarterlyEligible(
      LocalDate signalDate,
      MultiTimeframeStrategyConfig config,
      int yearlyCount,
      List<QuarterlyTrendResult> quarterlyEligible) {
    LocalDate quarterlyAsOf =
        CompletedCandleSelector.completedQuarterlyEnd(
            signalDate, config.isUseRunningHigherTimeframes());
    System.out.printf(
        "%n=== QUARTERLY ELIGIBLE (%d of %d yearly) as of %s ===%n",
        quarterlyEligible.size(), yearlyCount, quarterlyAsOf);
    for (QuarterlyTrendResult quarterly : quarterlyEligible) {
      System.out.printf(
          "%s : quarter=%s close=%.2f EMA5=%.2f EMA20=%.2f slope=%.2f%% ADX=%.2f%n",
          quarterly.getSymbol(),
          quarterly.getQuarter(),
          quarterly.getClose(),
          quarterly.getCurrentEma5(),
          quarterly.getCurrentEma20(),
          quarterly.getEmaSlope(),
          quarterly.getCurrentAdx());
    }
  }

  private void printMonthlyMatches(
      LocalDate signalDate, int quarterlyCount, List<MonthlyEntryResult> monthlyMatches) {
    LocalDate monthlyAsOf = CompletedCandleSelector.completedMonthlyEnd(signalDate);
    System.out.printf(
        "%n=== MONTHLY STRATEGY MATCHES (%d of %d quarterly) as of %s ===%n",
        monthlyMatches.size(), quarterlyCount, monthlyAsOf);
    printStrategyGroup(
        "Strategy A / EMA bullish crossover",
        MonthlyEntryStrategy.EMA_BULLISH_CROSSOVER,
        monthlyMatches);
    printStrategyGroup(
        "Strategy B / bullish reversal", MonthlyEntryStrategy.BULLISH_REVERSAL, monthlyMatches);
    printStrategyGroup(
        "Strategy C / bullish continuation",
        MonthlyEntryStrategy.BULLISH_CONTINUATION,
        monthlyMatches);
  }

  private void printStrategyGroup(
      String title, MonthlyEntryStrategy strategy, List<MonthlyEntryResult> monthlyMatches) {
    List<MonthlyEntryResult> group =
        monthlyMatches.stream()
            .filter(
                entry ->
                    entry.getTriggeredStrategies() != null
                        && entry.getTriggeredStrategies().contains(strategy))
            .toList();
    System.out.printf("%n--- %s (%d) ---%n", title, group.size());
    for (MonthlyEntryResult entry : group) {
      System.out.printf(
          "%s : month=%s close=%.2f open=%.2f EMA5=%.2f EMA20=%.2f slope=%.2f%% green=%s strategies=%s%n",
          entry.getSymbol(),
          entry.getMonth(),
          entry.getCurClose(),
          entry.getCurOpen(),
          entry.getCurEma5(),
          entry.getCurEma20(),
          entry.getEmaSlope(),
          entry.isGreenCandle(),
          entry.getTriggeredStrategies());
    }
  }
}
