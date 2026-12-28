package com.equityseer.service.engine.backtest;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Point-in-time universe: membership lists keyed by rebalance date, each built only from data
 * before that date.
 */
public final class UniverseSchedule {

  private final NavigableMap<LocalDate, List<String>> members;

  public UniverseSchedule(Map<LocalDate, List<String>> members) {
    this.members = Collections.unmodifiableNavigableMap(new TreeMap<>(members));
  }

  /** Members from the latest rebalance on or before {@code date}; empty before the first one. */
  public List<String> membersAt(LocalDate date) {
    Map.Entry<LocalDate, List<String>> entry = members.floorEntry(date);
    return entry == null ? List.of() : entry.getValue();
  }

  public Set<String> allSymbols() {
    Set<String> symbols = new TreeSet<>();
    members.values().forEach(symbols::addAll);
    return symbols;
  }

  public NavigableMap<LocalDate, List<String>> rebalances() {
    return members;
  }
}
