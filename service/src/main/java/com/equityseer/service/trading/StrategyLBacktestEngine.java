package com.equityseer.service.trading;

import com.equityseer.config.StrategyLConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.service.technical.TechnicalAnalysisService;
import com.equityseer.type.TimeFrame;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class StrategyLBacktestEngine {

  private final StockOHLCVService stockOHLCVService;
  private final TechnicalAnalysisService technicalAnalysisService;
  private final StrategyLEvaluator evaluator;
  private Map<String, Market> cachedMarkets = Map.of();
  private LocalDate cacheFrom;
  private LocalDate cacheTo;

  public StrategyLBacktestResult run(
      String experiment,
      List<String> symbols,
      LocalDate from,
      LocalDate to,
      StrategyLConfig config,
      List<StockOHLCV> benchmarkDaily) {
    Map<String, Market> markets = cachedMarkets(symbols, from, to);
    List<Candidate> candidates = collectCandidates(markets, from, to, config);
    return simulate(experiment, candidates, markets, benchmarkDaily, from, to, config);
  }

  private Map<String, Market> cachedMarkets(List<String> symbols, LocalDate from, LocalDate to) {
    if (from.equals(cacheFrom) && to.equals(cacheTo) && !cachedMarkets.isEmpty()) {
      return cachedMarkets;
    }
    cachedMarkets = loadMarkets(symbols, from, to);
    cacheFrom = from;
    cacheTo = to;
    return cachedMarkets;
  }

  private Map<String, Market> loadMarkets(List<String> symbols, LocalDate from, LocalDate to) {
    Map<String, Market> markets = new HashMap<>();
    LocalDate historyStart = from.minusYears(25);
    for (String symbol : symbols) {
      List<StockOHLCV> daily = stockOHLCVService.findBySymbolAndDateRange(symbol, historyStart, to);
      if (daily == null || daily.size() < 30) {
        continue;
      }
      daily = oldestFirst(daily);
      Market market = market(daily);
      if (hasCandidate(symbol, market, from, to)) {
        markets.put(symbol, market);
      }
    }
    return markets;
  }

  private boolean hasCandidate(String symbol, Market market, LocalDate from, LocalDate to) {
    YearMonth cursor = YearMonth.from(from);
    YearMonth end = YearMonth.from(to);
    StrategyLConfig probe =
        StrategyLConfig.defaults().toBuilder()
            .useAdxFilter(false)
            .requireSlopeReversal(false)
            .requireStrongBullishCandle(false)
            .build();
    while (!cursor.isAfter(end)) {
      StrategyLEvaluator.MonthlySetup setup =
          evaluator.monthlySetup(
              symbol,
              cursor.atEndOfMonth(),
              probe,
              market.yearly(),
              market.quarterly(),
              market.monthly());
      if (setup != null && setup.passed()) {
        return true;
      }
      cursor = cursor.plusMonths(1);
    }
    return false;
  }

  private Market market(List<StockOHLCV> daily) {
    return new Market(
        daily,
        stockOHLCVService.aggregate(daily, TimeFrame.YEARLY),
        stockOHLCVService.aggregate(daily, TimeFrame.QUARTERLY),
        stockOHLCVService.aggregate(daily, TimeFrame.MONTHLY),
        stockOHLCVService.aggregate(daily, TimeFrame.WEEKLY));
  }

  private List<Candidate> collectCandidates(
      Map<String, Market> markets, LocalDate from, LocalDate to, StrategyLConfig config) {
    List<Candidate> candidates = new ArrayList<>();
    Set<String> used = new HashSet<>();
    for (Map.Entry<String, Market> entry : markets.entrySet()) {
      candidates.addAll(symbolCandidates(entry.getKey(), entry.getValue(), from, to, config, used));
    }
    candidates.sort(Comparator.comparing(Candidate::entryDate));
    return candidates;
  }

  private List<Candidate> symbolCandidates(
      String symbol,
      Market market,
      LocalDate from,
      LocalDate to,
      StrategyLConfig config,
      Set<String> used) {
    List<Candidate> candidates = new ArrayList<>();
    YearMonth cursor = YearMonth.from(from);
    YearMonth end = YearMonth.from(to);
    while (!cursor.isAfter(end)) {
      LocalDate monthEnd = cursor.atEndOfMonth();
      addCandidate(symbol, market, monthEnd, to, config, used, candidates);
      cursor = cursor.plusMonths(1);
    }
    return candidates;
  }

  private void addCandidate(
      String symbol,
      Market market,
      LocalDate monthEnd,
      LocalDate to,
      StrategyLConfig config,
      Set<String> used,
      List<Candidate> candidates) {
    StrategyLEvaluator.MonthlySetup setup =
        evaluator.monthlySetup(
            symbol, monthEnd, config, market.yearly(), market.quarterly(), market.monthly());
    String key = symbol + "|" + monthEnd;
    if (setup == null || !setup.passed() || !used.add(key)) {
      return;
    }
    StrategyLEvaluator.Confirmation confirmation =
        evaluator.confirmation(symbol, config, monthEnd, market.weekly());
    if (confirmation == null) {
      return;
    }
    LocalDate entryDate = nextSession(market.daily(), confirmation.week().plusDays(6));
    if (entryDate == null || entryDate.isAfter(to)) {
      return;
    }
    candidates.add(
        new Candidate(symbol, monthEnd, confirmation.week(), entryDate, confirmation.atr()));
  }

  private StrategyLBacktestResult simulate(
      String experiment,
      List<Candidate> candidates,
      Map<String, Market> markets,
      List<StockOHLCV> benchmarkDaily,
      LocalDate from,
      LocalDate to,
      StrategyLConfig config) {
    Portfolio portfolio = new Portfolio(config.getInitialCapital());
    List<LocalDate> sessions = sessions(benchmarkDaily, from, to);
    int candidateIndex = 0;
    for (LocalDate session : sessions) {
      exitPositions(portfolio, markets, session, config);
      candidateIndex = enter(portfolio, candidates, candidateIndex, markets, session, config);
      portfolio.mark(markets, session);
    }
    closeAll(portfolio, markets, to, config);
    return StrategyLPerformance.summarize(experiment, config, portfolio);
  }

  private int enter(
      Portfolio portfolio,
      List<Candidate> candidates,
      int index,
      Map<String, Market> markets,
      LocalDate session,
      StrategyLConfig config) {
    while (index < candidates.size() && !candidates.get(index).entryDate().isAfter(session)) {
      Candidate candidate = candidates.get(index);
      index++;
      if (candidate.entryDate().isBefore(session)) {
        continue;
      }
      open(portfolio, candidate, markets.get(candidate.symbol()), config);
    }
    return index;
  }

  private void open(
      Portfolio portfolio, Candidate candidate, Market market, StrategyLConfig config) {
    if (market == null || portfolio.openCount() >= config.getMaxHoldings()) {
      return;
    }
    if (portfolio.holds(candidate.symbol()) && !config.isPyramidingEnabled()) {
      return;
    }
    StockOHLCV bar = barOn(market.daily(), candidate.entryDate());
    if (bar == null) {
      return;
    }
    double entry = StrategyLRules.buyPrice(bar.getOpen().doubleValue(), config);
    double stop = StrategyLRules.initialStop(entry, candidate.atr(), config);
    int qty =
        StrategyLRules.quantity(
            portfolio.equity(), portfolio.cash(), portfolio.exposure(), entry, stop, config);
    if (qty <= 0) {
      return;
    }
    double cost = StrategyLRules.sideCost(entry * qty, true, config);
    portfolio.open(candidate, entry, stop, qty, cost);
  }

  private void exitPositions(
      Portfolio portfolio, Map<String, Market> markets, LocalDate session, StrategyLConfig config) {
    for (String symbol : new ArrayList<>(portfolio.symbols())) {
      Position position = portfolio.position(symbol);
      Market market = markets.get(symbol);
      StockOHLCV bar = market == null ? null : barOn(market.daily(), session);
      if (position == null || bar == null) {
        continue;
      }
      updateTrail(position, market, session, config);
      maybeExit(portfolio, position, market, bar, session, config);
    }
  }

  private void maybeExit(
      Portfolio portfolio,
      Position position,
      Market market,
      StockOHLCV bar,
      LocalDate session,
      StrategyLConfig config) {
    position.maxHigh = Math.max(position.maxHigh, bar.getHigh().doubleValue());
    double open = bar.getOpen().doubleValue();
    if (open < position.stop) {
      close(portfolio, position, session, open, "STOP", config);
      return;
    }
    if (monthlyExitDue(market, position, session)) {
      close(portfolio, position, session, open, "MONTHLY_EMA5", config);
      return;
    }
    if (bar.getLow().doubleValue() <= position.stop) {
      close(portfolio, position, session, position.stop, "STOP", config);
    }
  }

  private void updateTrail(
      Position position, Market market, LocalDate session, StrategyLConfig config) {
    LocalDate weekEnd =
        com.equityseer.util.CompletedCandleSelector.completedWeeklyEnd(session.minusDays(1));
    if (!weekEnd.isAfter(position.lastTrailSunday)) {
      return;
    }
    position.lastTrailSunday = weekEnd;
    StockOHLCV week = weekEnding(market.weekly(), weekEnd);
    if (week == null || week.getDate().isBefore(position.confirmationWeek)) {
      return;
    }
    position.highestWeeklyClose =
        Math.max(position.highestWeeklyClose, week.getClose().doubleValue());
    Double atr = weeklyAtr(market, week.getDate(), config);
    if (atr == null) {
      return;
    }
    double trail = StrategyLRules.trailingStop(position.highestWeeklyClose, atr, config);
    position.stop = StrategyLRules.effectiveStop(position.stop, trail);
  }

  private boolean monthlyExitDue(Market market, Position position, LocalDate session) {
    if (position.lastSession == null || !crossedMonth(position.lastSession, session)) {
      position.lastSession = session;
      return false;
    }
    position.lastSession = session;
    LocalDate completed = YearMonth.from(session).minusMonths(1).atEndOfMonth();
    if (position.entryDate.isAfter(completed)) {
      return false;
    }
    return monthlyCloseBelowEma(market, completed);
  }

  private boolean monthlyCloseBelowEma(Market market, LocalDate monthEnd) {
    List<StockOHLCV> months = StrategyLEvaluator.completedMonthly(market.monthly(), monthEnd);
    if (months.isEmpty()) {
      return false;
    }
    List<com.equityseer.modal.TechnicalIndicator<Double>> ema =
        technicalAnalysisService.calculateEMA(market.daily().get(0).getSymbol(), months, 5);
    if (ema == null || ema.isEmpty() || ema.get(0).getValue() == null) {
      return false;
    }
    return months.get(0).getClose().doubleValue() < ema.get(0).getValue();
  }

  private void closeAll(
      Portfolio portfolio, Map<String, Market> markets, LocalDate to, StrategyLConfig config) {
    for (String symbol : new ArrayList<>(portfolio.symbols())) {
      Position position = portfolio.position(symbol);
      StockOHLCV bar = lastBar(markets.get(symbol).daily(), to);
      if (position != null && bar != null) {
        close(portfolio, position, bar.getDate(), bar.getClose().doubleValue(), "END", config);
      }
    }
  }

  private void close(
      Portfolio portfolio,
      Position position,
      LocalDate date,
      double rawPrice,
      String reason,
      StrategyLConfig config) {
    double exit = StrategyLRules.sellPrice(rawPrice, config);
    double cost = StrategyLRules.sideCost(exit * position.quantity, false, config);
    portfolio.close(position, date, exit, cost, reason);
  }

  private Double weeklyAtr(Market market, LocalDate weekMonday, StrategyLConfig config) {
    List<StockOHLCV> weeks =
        StrategyLEvaluator.completedWeekly(market.weekly(), weekMonday.plusDays(6));
    int index = -1;
    for (int i = 0; i < weeks.size(); i++) {
      if (weeks.get(i).getDate().equals(weekMonday)) {
        index = i;
        break;
      }
    }
    if (index < 0) {
      return null;
    }
    List<com.equityseer.modal.TechnicalIndicator<Double>> atr =
        technicalAnalysisService.calculateATR(
            market.daily().get(0).getSymbol(), weeks, config.getWeeklyAtrPeriod());
    if (atr == null || atr.size() <= index || atr.get(index).getValue() == null) {
      return null;
    }
    return atr.get(index).getValue();
  }

  static LocalDate nextSession(List<StockOHLCV> dailyOldest, LocalDate after) {
    for (StockOHLCV bar : dailyOldest) {
      if (bar.getDate().isAfter(after)) {
        return bar.getDate();
      }
    }
    return null;
  }

  private static boolean crossedMonth(LocalDate previous, LocalDate session) {
    return previous.getMonth() != session.getMonth() || previous.getYear() != session.getYear();
  }

  private static List<LocalDate> sessions(
      List<StockOHLCV> benchmark, LocalDate from, LocalDate to) {
    List<LocalDate> dates = new ArrayList<>();
    for (StockOHLCV bar : oldestFirst(benchmark)) {
      if (!bar.getDate().isBefore(from) && !bar.getDate().isAfter(to)) {
        dates.add(bar.getDate());
      }
    }
    return dates;
  }

  private static StockOHLCV barOn(List<StockOHLCV> dailyOldest, LocalDate date) {
    for (StockOHLCV bar : dailyOldest) {
      if (bar.getDate().equals(date)) {
        return bar;
      }
      if (bar.getDate().isAfter(date)) {
        return null;
      }
    }
    return null;
  }

  private static StockOHLCV lastBar(List<StockOHLCV> dailyOldest, LocalDate to) {
    StockOHLCV last = null;
    for (StockOHLCV bar : dailyOldest) {
      if (bar.getDate().isAfter(to)) {
        break;
      }
      last = bar;
    }
    return last;
  }

  private static StockOHLCV weekEnding(List<StockOHLCV> weeklyNewest, LocalDate sunday) {
    LocalDate monday = sunday.minusDays(6);
    for (StockOHLCV week : weeklyNewest) {
      if (week.getDate().equals(monday)) {
        return week;
      }
    }
    return null;
  }

  private static List<StockOHLCV> oldestFirst(List<StockOHLCV> daily) {
    List<StockOHLCV> copy = new ArrayList<>(daily);
    copy.sort(Comparator.comparing(StockOHLCV::getDate));
    return copy;
  }

  record Market(
      List<StockOHLCV> daily,
      List<StockOHLCV> yearly,
      List<StockOHLCV> quarterly,
      List<StockOHLCV> monthly,
      List<StockOHLCV> weekly) {}

  record Candidate(
      String symbol,
      LocalDate signalMonth,
      LocalDate confirmationWeek,
      LocalDate entryDate,
      double atr) {}

  static final class Position {
    final Candidate candidate;
    final LocalDate entryDate;
    final LocalDate confirmationWeek;
    final double entryPrice;
    final int quantity;
    final double entryCost;
    double stop;
    double highestWeeklyClose;
    double maxHigh;
    LocalDate lastTrailSunday;
    LocalDate lastSession;

    Position(Candidate candidate, double entryPrice, double stop, int quantity, double entryCost) {
      this.candidate = candidate;
      this.entryDate = candidate.entryDate();
      this.confirmationWeek = candidate.confirmationWeek();
      this.entryPrice = entryPrice;
      this.stop = stop;
      this.quantity = quantity;
      this.entryCost = entryCost;
      this.highestWeeklyClose = entryPrice;
      this.maxHigh = entryPrice;
      this.lastTrailSunday = candidate.confirmationWeek().plusDays(6);
      this.lastSession = candidate.entryDate();
    }
  }

  static final class Portfolio {
    private final double initial;
    private double cash;
    private double equity;
    private double exposure;
    private int maxConcurrent;
    private double exposureSum;
    private int marks;
    private final Map<String, Position> open = new HashMap<>();
    private final List<StrategyLTrade> trades = new ArrayList<>();
    private final List<double[]> curve = new ArrayList<>();

    Portfolio(double initial) {
      this.initial = initial;
      this.cash = initial;
      this.equity = initial;
    }

    double equity() {
      return equity;
    }

    double cash() {
      return cash;
    }

    double exposure() {
      return exposure;
    }

    int openCount() {
      return open.size();
    }

    boolean holds(String symbol) {
      return open.containsKey(symbol);
    }

    Set<String> symbols() {
      return open.keySet();
    }

    Position position(String symbol) {
      return open.get(symbol);
    }

    void open(Candidate candidate, double entry, double stop, int qty, double cost) {
      cash -= entry * qty + cost;
      open.put(candidate.symbol(), new Position(candidate, entry, stop, qty, cost));
    }

    void close(Position position, LocalDate date, double exit, double cost, String reason) {
      double proceeds = exit * position.quantity - cost;
      cash += proceeds;
      double pnl = proceeds - (position.entryPrice * position.quantity + position.entryCost);
      double invested = position.entryPrice * position.quantity;
      trades.add(
          StrategyLTrade.builder()
              .symbol(position.candidate.symbol())
              .signalMonth(position.candidate.signalMonth())
              .confirmationWeek(position.confirmationWeek)
              .entryDate(position.entryDate)
              .exitDate(date)
              .entryPrice(position.entryPrice)
              .exitPrice(exit)
              .quantity(position.quantity)
              .pnl(pnl)
              .returnPct(invested == 0.0 ? 0.0 : pnl / invested * 100.0)
              .maxFavorablePct(
                  invested == 0.0
                      ? 0.0
                      : (position.maxHigh - position.entryPrice) / position.entryPrice * 100.0)
              .exitReason(reason)
              .holdingDays((int) (date.toEpochDay() - position.entryDate.toEpochDay()))
              .build());
      open.remove(position.candidate.symbol());
    }

    void mark(Map<String, Market> markets, LocalDate session) {
      exposure = 0.0;
      double marked = cash;
      for (Position position : open.values()) {
        StockOHLCV bar = barOn(markets.get(position.candidate.symbol()).daily(), session);
        double price = bar == null ? position.entryPrice : bar.getClose().doubleValue();
        marked += price * position.quantity;
        exposure += price * position.quantity;
      }
      equity = marked;
      maxConcurrent = Math.max(maxConcurrent, open.size());
      exposureSum += equity == 0.0 ? 0.0 : exposure / equity;
      marks++;
      curve.add(new double[] {session.toEpochDay(), equity});
    }

    double initial() {
      return initial;
    }

    List<StrategyLTrade> trades() {
      return trades;
    }

    List<double[]> curve() {
      return curve;
    }

    int maxConcurrent() {
      return maxConcurrent;
    }

    double averageExposure() {
      return marks == 0 ? 0.0 : exposureSum / marks;
    }

    double finalEquity() {
      return equity;
    }
  }
}
