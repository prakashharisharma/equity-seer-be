package com.equityseer.entity.trading;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BacktestResult {

  private String experimentId;
  private String experimentName;
  private double initialCapital;
  private double finalEquity;
  private double totalReturn;
  private int totalTrades;
  private List<PortfolioPosition> closedPositions;
}
