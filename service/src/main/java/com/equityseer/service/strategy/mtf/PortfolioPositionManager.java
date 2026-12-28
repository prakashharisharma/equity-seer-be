package com.equityseer.service.strategy.mtf;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;

@Getter
public class PortfolioPositionManager {

  private final Map<String, OpenPosition> openPositions = new LinkedHashMap<>();
  private final List<ClosedTrade> closedTrades = new ArrayList<>();
  private double cash;
  private double peakEquity;

  public PortfolioPositionManager(double initialCash) {
    this.cash = initialCash;
    this.peakEquity = initialCash;
  }

  public boolean hasPosition(String symbol) {
    return openPositions.containsKey(symbol);
  }

  public int openCount() {
    return openPositions.size();
  }

  public boolean open(OpenPosition position, double costs) {
    if (hasPosition(position.getSymbol())) {
      return false;
    }
    double notional = position.getEntryPrice() * position.getQuantity();
    if (cash < notional + costs) {
      return false;
    }
    cash -= notional + costs;
    openPositions.put(position.getSymbol(), position);
    return true;
  }

  public ClosedTrade close(
      String symbol, double exitPrice, double costs, java.time.LocalDate exitDate) {
    OpenPosition position = openPositions.remove(symbol);
    if (position == null) {
      return null;
    }
    double proceeds = exitPrice * position.getQuantity();
    cash += proceeds - costs;
    double pnl = proceeds - position.getEntryPrice() * position.getQuantity() - costs;
    ClosedTrade trade = toTrade(position, exitPrice, costs, exitDate, pnl);
    closedTrades.add(trade);
    return trade;
  }

  public double markToMarket(Map<String, Double> lastCloseBySymbol) {
    double invested = 0.0;
    for (OpenPosition position : openPositions.values()) {
      double price = lastCloseBySymbol.getOrDefault(position.getSymbol(), position.getEntryPrice());
      invested += price * position.getQuantity();
    }
    double equity = cash + invested;
    peakEquity = Math.max(peakEquity, equity);
    return equity;
  }

  public double investedValue(Map<String, Double> lastCloseBySymbol) {
    double invested = 0.0;
    for (OpenPosition position : openPositions.values()) {
      double price = lastCloseBySymbol.getOrDefault(position.getSymbol(), position.getEntryPrice());
      invested += price * position.getQuantity();
    }
    return invested;
  }

  private static ClosedTrade toTrade(
      OpenPosition position,
      double exitPrice,
      double costs,
      java.time.LocalDate exitDate,
      double pnl) {
    int months =
        (int) java.time.temporal.ChronoUnit.MONTHS.between(position.getEntryDate(), exitDate);
    return ClosedTrade.builder()
        .symbol(position.getSymbol())
        .signalDate(position.getSignalDate())
        .entryDate(position.getEntryDate())
        .exitDate(exitDate)
        .entryPrice(position.getEntryPrice())
        .exitPrice(exitPrice)
        .quantity(position.getQuantity())
        .pnl(pnl)
        .costs(costs)
        .holdingMonths(Math.max(months, 0))
        .strategies(position.getStrategies())
        .build();
  }
}
