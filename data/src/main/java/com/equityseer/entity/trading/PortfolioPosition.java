package com.equityseer.entity.trading;

import com.equityseer.type.MonthlyEntryStrategy;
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
public class PortfolioPosition {

  private Long id;
  private String symbol;
  private LocalDate entryDate;
  private Double entryPrice;
  private Integer quantity;
  private Double stopLoss;
  private Double trailingStop;
  private Double target;
  private Set<MonthlyEntryStrategy> entryStrategies;
  private Double currentPrice;
  private Double highestCloseSinceEntry;
  private Double unrealizedPnL;
  private Double unrealizedPnLPercentage;
  private LocalDate exitDate;
  private Double exitPrice;
  private String exitReason;
  private Double realizedPnL;
  private Double realizedPnLPercentage;
  private boolean isClosed;
}
