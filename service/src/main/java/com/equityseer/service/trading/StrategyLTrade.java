package com.equityseer.service.trading;

import java.time.LocalDate;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class StrategyLTrade {
  private final String symbol;
  private final LocalDate signalMonth;
  private final LocalDate confirmationWeek;
  private final LocalDate entryDate;
  private final LocalDate exitDate;
  private final double entryPrice;
  private final double exitPrice;
  private final int quantity;
  private final double pnl;
  private final double returnPct;
  private final double maxFavorablePct;
  private final String exitReason;
  private final int holdingDays;
}
