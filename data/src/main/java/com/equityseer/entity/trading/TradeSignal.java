package com.equityseer.entity.trading;

import com.equityseer.type.MarketRegime;
import com.equityseer.type.MonthlyEntryStrategy;
import com.equityseer.type.TradingSignal;
import java.time.LocalDate;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TradeSignal {

  private String symbol;
  private LocalDate signalDate;
  private TradingSignal signalType;
  private Set<MonthlyEntryStrategy> triggeredStrategies;
  private Double entryPrice;
  private Double stopLoss;
  private Double target;
  private Double yearlyEma5;
  private Double yearlyEma20;
  private Double yearlyEmaSlope;
  private Double quarterlyEma5;
  private Double quarterlyEma20;
  private Double quarterlyEmaSlope;
  private Double quarterlyAdx;
  private Double monthlyEma5;
  private Double monthlyEma20;
  private Double monthlyEmaSlope;
  private Double monthlyAdx;
  private Double monthlyAtr;
  private MarketRegime marketRegime;
  private Double emaSeparation;
}
