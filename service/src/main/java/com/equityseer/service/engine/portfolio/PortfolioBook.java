package com.equityseer.service.engine.portfolio;

import com.equityseer.modal.engine.ClosedTrade;
import com.equityseer.modal.engine.EquityPoint;
import com.equityseer.modal.engine.SimulationResult;
import com.equityseer.modal.engine.SkippedSignal;
import com.equityseer.modal.engine.TradeFill;
import com.equityseer.modal.engine.TradeSignal;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Cash, open holdings and the trade log of one simulation. */
final class PortfolioBook {

  private final Map<String, Holding> holdings = new LinkedHashMap<>();
  private final List<ClosedTrade> trades = new ArrayList<>();
  private final List<EquityPoint> equityCurve = new ArrayList<>();
  private final List<SkippedSignal> skipped = new ArrayList<>();
  private BigDecimal cash;
  private BigDecimal totalCosts = BigDecimal.ZERO;

  PortfolioBook(BigDecimal initialCapital) {
    this.cash = initialCapital;
  }

  BigDecimal cash() {
    return cash;
  }

  boolean holds(String symbol) {
    return holdings.containsKey(symbol);
  }

  Set<String> heldSymbols() {
    return new LinkedHashSet<>(holdings.keySet());
  }

  List<Holding> holdings() {
    return new ArrayList<>(holdings.values());
  }

  int size() {
    return holdings.size();
  }

  BigDecimal invested() {
    return holdings.values().stream()
        .map(Holding::marketValue)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  BigDecimal equity() {
    return cash.add(invested());
  }

  BigDecimal openRisk() {
    return holdings.values().stream()
        .map(Holding::openRisk)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  BigDecimal sectorValue(String sector) {
    return holdings.values().stream()
        .filter(holding -> sector.equals(holding.sector))
        .map(Holding::marketValue)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  void buy(Holding holding, TradeFill fill) {
    cash = cash.subtract(value(fill)).subtract(fill.costs());
    totalCosts = totalCosts.add(fill.costs());
    holding.fills.add(fill);
    holdings.put(holding.symbol(), holding);
  }

  void sell(Holding holding, TradeFill fill) {
    cash = cash.add(value(fill)).subtract(fill.costs());
    totalCosts = totalCosts.add(fill.costs());
    holding.fills.add(fill);
  }

  void close(Holding holding) {
    holdings.remove(holding.symbol());
    trades.add(toTrade(holding));
  }

  void skip(TradeSignal signal, LocalDate date, String reason) {
    double score = signal.score() == null ? 0.0 : signal.score().total();
    skipped.add(new SkippedSignal(date, signal.symbol(), signal.strategy(), score, reason));
  }

  /** End-of-day value; a second call for the same date replaces the first. */
  void record(LocalDate date) {
    EquityPoint point = new EquityPoint(date, equity(), cash, invested(), holdings.size());
    if (!equityCurve.isEmpty() && equityCurve.getLast().date().equals(date)) {
      equityCurve.set(equityCurve.size() - 1, point);
    } else {
      equityCurve.add(point);
    }
  }

  SimulationResult result(LocalDate start, LocalDate end, BigDecimal initialCapital) {
    return new SimulationResult(
        start, end, initialCapital, equity(), totalCosts, trades, equityCurve, skipped);
  }

  private static ClosedTrade toTrade(Holding holding) {
    TradeFill entry = holding.fills.getFirst();
    TradeFill last = holding.fills.getLast();
    BigDecimal sold = BigDecimal.ZERO;
    BigDecimal costs = BigDecimal.ZERO;
    for (TradeFill fill : holding.fills) {
      costs = costs.add(fill.costs());
      if (!fill.buy()) {
        sold = sold.add(value(fill));
      }
    }
    BigDecimal gross = sold.subtract(value(entry));
    BigDecimal net = gross.subtract(costs);
    BigDecimal initialStop = BigDecimal.valueOf(holding.state.initialStop());
    BigDecimal initialRisk =
        entry.price().subtract(initialStop).multiply(BigDecimal.valueOf(entry.quantity()));
    double rMultiple =
        initialRisk.signum() <= 0
            ? 0.0
            : net.divide(initialRisk, 6, RoundingMode.HALF_UP).doubleValue();
    return new ClosedTrade(
        holding.symbol(),
        holding.signal.strategy(),
        holding.signal.asOf(),
        holding.signal.score() == null ? 0.0 : holding.signal.score().total(),
        entry.date(),
        last.date(),
        entry.price(),
        initialStop,
        entry.quantity(),
        gross,
        costs,
        net,
        rMultiple,
        ChronoUnit.DAYS.between(entry.date(), last.date()),
        last.reason(),
        holding.fills);
  }

  private static BigDecimal value(TradeFill fill) {
    return fill.price().multiply(BigDecimal.valueOf(fill.quantity()));
  }
}
