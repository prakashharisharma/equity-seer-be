package com.equityseer.service.trading;

import com.equityseer.config.MultiTimeframeStrategyConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.entity.trading.PortfolioPosition;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.type.TimeFrame;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class PortfolioPositionManager {

  private final StockOHLCVService stockOHLCVService;

  private final Map<String, PortfolioPosition> openPositions = new HashMap<>();
  private final List<PortfolioPosition> closedPositions = new ArrayList<>();

  /**
   * Open a new position.
   *
   * @param symbol Stock symbol
   * @param entryDate Entry date
   * @param entryPrice Entry price
   * @param quantity Position size
   * @param stopLoss Stop loss price
   * @param target Target price
   * @param entryStrategies Triggered entry strategies
   * @return Created position
   */
  public PortfolioPosition openPosition(
      String symbol,
      LocalDate entryDate,
      Double entryPrice,
      Integer quantity,
      Double stopLoss,
      Double target,
      com.equityseer.type.MonthlyEntryStrategy... entryStrategies) {

    if (openPositions.containsKey(symbol)) {
      log.warn("Position already exists for symbol: {}", symbol);
      return null;
    }

    PortfolioPosition position =
        PortfolioPosition.builder()
            .symbol(symbol)
            .entryDate(entryDate)
            .entryPrice(entryPrice)
            .quantity(quantity)
            .stopLoss(stopLoss)
            .trailingStop(stopLoss)
            .target(target)
            .currentPrice(entryPrice)
            .highestCloseSinceEntry(entryPrice)
            .unrealizedPnL(0.0)
            .unrealizedPnLPercentage(0.0)
            .isClosed(false)
            .build();

    openPositions.put(symbol, position);
    log.info("Opened position for {}: {} shares at {}", symbol, quantity, entryPrice);

    return position;
  }

  /**
   * Close an existing position.
   *
   * @param symbol Stock symbol
   * @param exitDate Exit date
   * @param exitPrice Exit price
   * @param exitReason Reason for exit
   * @return Closed position
   */
  public PortfolioPosition closePosition(
      String symbol, LocalDate exitDate, Double exitPrice, String exitReason) {

    PortfolioPosition position = openPositions.remove(symbol);
    if (position == null) {
      log.warn("No open position found for symbol: {}", symbol);
      return null;
    }

    position.setExitDate(exitDate);
    position.setExitPrice(exitPrice);
    position.setExitReason(exitReason);
    position.setCurrentPrice(exitPrice);

    // Calculate realized PnL
    double realizedPnL = (exitPrice - position.getEntryPrice()) * position.getQuantity();
    double realizedPnLPercentage =
        ((exitPrice - position.getEntryPrice()) / position.getEntryPrice()) * 100.0;

    position.setRealizedPnL(realizedPnL);
    position.setRealizedPnLPercentage(realizedPnLPercentage);
    position.setClosed(true);

    closedPositions.add(position);
    log.info(
        "Closed position for {}: PnL={} ({}) at {}",
        symbol,
        realizedPnL,
        String.format("%.2f%%", realizedPnLPercentage),
        exitPrice);

    return position;
  }

  /**
   * Update position with current price and recalculate PnL.
   *
   * @param symbol Stock symbol
   * @param currentDate Current date
   * @param currentPrice Current price
   * @return Updated position
   */
  public PortfolioPosition updatePosition(
      String symbol, LocalDate currentDate, double currentPrice) {

    PortfolioPosition position = openPositions.get(symbol);
    if (position == null) {
      return null;
    }

    position.setCurrentPrice(currentPrice);

    // Update highest close since entry
    if (currentPrice > position.getHighestCloseSinceEntry()) {
      position.setHighestCloseSinceEntry(currentPrice);
    }

    // Calculate unrealized PnL
    double unrealizedPnL = (currentPrice - position.getEntryPrice()) * position.getQuantity();
    double unrealizedPnLPercentage =
        ((currentPrice - position.getEntryPrice()) / position.getEntryPrice()) * 100.0;

    position.setUnrealizedPnL(unrealizedPnL);
    position.setUnrealizedPnLPercentage(unrealizedPnLPercentage);

    return position;
  }

  /**
   * Get open position for a symbol.
   *
   * @param symbol Stock symbol
   * @return Optional containing the position if exists
   */
  public Optional<PortfolioPosition> getOpenPosition(String symbol) {
    return Optional.ofNullable(openPositions.get(symbol));
  }

  /**
   * Get all open positions.
   *
   * @return List of open positions
   */
  public List<PortfolioPosition> getAllOpenPositions() {
    return new ArrayList<>(openPositions.values());
  }

  /**
   * Get all closed positions.
   *
   * @return List of closed positions
   */
  public List<PortfolioPosition> getAllClosedPositions() {
    return new ArrayList<>(closedPositions);
  }

  /**
   * Get count of open positions.
   *
   * @return Number of open positions
   */
  public int getOpenPositionCount() {
    return openPositions.size();
  }

  /**
   * Check if position exists for symbol.
   *
   * @param symbol Stock symbol
   * @return true if position exists
   */
  public boolean hasOpenPosition(String symbol) {
    return openPositions.containsKey(symbol);
  }

  /**
   * Calculate total unrealized PnL of all open positions.
   *
   * @return Total unrealized PnL
   */
  public double getTotalUnrealizedPnL() {
    return openPositions.values().stream().mapToDouble(PortfolioPosition::getUnrealizedPnL).sum();
  }

  /**
   * Calculate total realized PnL of all closed positions.
   *
   * @return Total realized PnL
   */
  public double getTotalRealizedPnL() {
    return closedPositions.stream().mapToDouble(PortfolioPosition::getRealizedPnL).sum();
  }

  /**
   * Update all open positions with current prices.
   *
   * @param currentDate Current date
   * @param config Strategy configuration
   */
  public void updateAllPositions(LocalDate currentDate, MultiTimeframeStrategyConfig config) {
    for (PortfolioPosition position : openPositions.values()) {
      try {
        // Get latest price for the symbol
        List<StockOHLCV> data =
            stockOHLCVService.get(position.getSymbol(), TimeFrame.MONTHLY, 1, currentDate);
        if (data != null && !data.isEmpty()) {
          double currentPrice = data.get(0).getClose().doubleValue();
          updatePosition(position.getSymbol(), currentDate, currentPrice);
        }
      } catch (Exception e) {
        log.error("Error updating position for {}", position.getSymbol(), e);
      }
    }
  }

  /** Clear all positions (for testing or reset). */
  public void clearAllPositions() {
    openPositions.clear();
    closedPositions.clear();
    log.info("Cleared all positions");
  }
}
