package com.equityseer.service.trading;

import com.equityseer.entity.trading.BacktestResult;
import com.equityseer.entity.trading.ComparisonReport;
import com.equityseer.entity.trading.PerformanceMetrics;
import com.equityseer.entity.trading.PortfolioPosition;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class BacktestPerformanceAnalyzer {

  /**
   * Analyze backtest performance and calculate metrics.
   *
   * @param result Backtest result
   * @param startDate Backtest start date
   * @param endDate Backtest end date
   * @return PerformanceMetrics with calculated metrics
   */
  public PerformanceMetrics analyzePerformance(
      BacktestResult result, LocalDate startDate, LocalDate endDate) {

    List<PortfolioPosition> trades = result.getClosedPositions();
    if (trades.isEmpty()) {
      return buildEmptyMetrics(result);
    }

    // Separate winning and losing trades
    List<PortfolioPosition> winningTrades =
        trades.stream().filter(t -> t.getRealizedPnL() > 0).collect(Collectors.toList());

    List<PortfolioPosition> losingTrades =
        trades.stream().filter(t -> t.getRealizedPnL() < 0).collect(Collectors.toList());

    // Calculate basic metrics
    int totalTrades = trades.size();
    int winningTradesCount = winningTrades.size();
    int losingTradesCount = losingTrades.size();
    double winRate = totalTrades > 0 ? ((double) winningTradesCount / totalTrades) * 100.0 : 0.0;

    // Calculate profit/loss amounts
    double totalProfit =
        winningTrades.stream().mapToDouble(PortfolioPosition::getRealizedPnL).sum();
    double totalLoss =
        Math.abs(losingTrades.stream().mapToDouble(PortfolioPosition::getRealizedPnL).sum());

    // Calculate profit factor
    double profitFactor =
        totalLoss > 0 ? totalProfit / totalLoss : (totalProfit > 0 ? Double.MAX_VALUE : 0.0);

    // Calculate average win/loss
    double avgWin = winningTradesCount > 0 ? totalProfit / winningTradesCount : 0.0;
    double avgLoss = losingTradesCount > 0 ? totalLoss / losingTradesCount : 0.0;

    // Calculate expectancy
    double expectancy = totalTrades > 0 ? (totalProfit - totalLoss) / totalTrades : 0.0;

    // Calculate CAGR
    double years = ChronoUnit.DAYS.between(startDate, endDate) / 365.25;
    double cagr = calculateCagr(result, years);

    // Calculate maximum drawdown
    double maxDrawdown = calculateMaxDrawdown(trades, result.getInitialCapital());

    // Calculate average holding period
    double avgHoldingPeriod = calculateAvgHoldingPeriod(trades);

    // Calculate Sharpe ratio (simplified, assumes risk-free rate = 0)
    double sharpeRatio = calculateSharpeRatio(trades, years);

    // Calculate portfolio exposure (average position value / portfolio equity)
    double portfolioExposure = calculatePortfolioExposure(trades, result.getInitialCapital());

    return PerformanceMetrics.builder()
        .experimentId(result.getExperimentId())
        .experimentName(result.getExperimentName())
        .initialCapital(result.getInitialCapital())
        .finalEquity(result.getFinalEquity())
        .totalReturn(result.getTotalReturn())
        .cagr(cagr)
        .maxDrawdown(maxDrawdown)
        .totalTrades(totalTrades)
        .winningTrades(winningTradesCount)
        .losingTrades(losingTradesCount)
        .winRate(winRate)
        .profitFactor(profitFactor)
        .avgWin(avgWin)
        .avgLoss(avgLoss)
        .expectancy(expectancy)
        .sharpeRatio(sharpeRatio)
        .avgHoldingPeriod(avgHoldingPeriod)
        .portfolioExposure(portfolioExposure)
        .build();
  }

  private PerformanceMetrics buildEmptyMetrics(BacktestResult result) {
    return PerformanceMetrics.builder()
        .experimentId(result.getExperimentId())
        .experimentName(result.getExperimentName())
        .initialCapital(result.getInitialCapital())
        .finalEquity(result.getFinalEquity())
        .totalReturn(result.getTotalReturn())
        .totalTrades(0)
        .winRate(0.0)
        .profitFactor(0.0)
        .build();
  }

  private double calculateCagr(BacktestResult result, double years) {
    if (years <= 0) {
      return 0.0;
    }
    return (Math.pow(result.getFinalEquity() / result.getInitialCapital(), 1.0 / years) - 1)
        * 100.0;
  }

  /**
   * Calculate maximum drawdown from trade history.
   *
   * @param trades List of closed positions
   * @param initialCapital Initial capital
   * @return Maximum drawdown percentage
   */
  private double calculateMaxDrawdown(List<PortfolioPosition> trades, double initialCapital) {

    if (trades.isEmpty()) {
      return 0.0;
    }

    // Sort trades by exit date
    List<PortfolioPosition> sortedTrades =
        trades.stream()
            .sorted(Comparator.comparing(PortfolioPosition::getExitDate))
            .collect(Collectors.toList());

    double peak = initialCapital;
    double maxDrawdown = 0.0;
    double currentEquity = initialCapital;

    for (PortfolioPosition trade : sortedTrades) {
      currentEquity += trade.getRealizedPnL();

      if (currentEquity > peak) {
        peak = currentEquity;
      }

      double drawdown = ((peak - currentEquity) / peak) * 100.0;
      if (drawdown > maxDrawdown) {
        maxDrawdown = drawdown;
      }
    }

    return maxDrawdown;
  }

  /**
   * Calculate average holding period in days.
   *
   * @param trades List of closed positions
   * @return Average holding period in days
   */
  private double calculateAvgHoldingPeriod(List<PortfolioPosition> trades) {

    if (trades.isEmpty()) {
      return 0.0;
    }

    long totalDays =
        trades.stream()
            .filter(t -> t.getEntryDate() != null && t.getExitDate() != null)
            .mapToLong(t -> ChronoUnit.DAYS.between(t.getEntryDate(), t.getExitDate()))
            .sum();

    return (double) totalDays / trades.size();
  }

  /**
   * Calculate Sharpe ratio (simplified).
   *
   * @param trades List of closed positions
   * @param years Number of years
   * @return Sharpe ratio
   */
  private double calculateSharpeRatio(List<PortfolioPosition> trades, double years) {

    if (trades.isEmpty() || years <= 0) {
      return 0.0;
    }

    // Calculate daily returns from trades
    List<Double> returns = new ArrayList<>();
    for (PortfolioPosition trade : trades) {
      if (trade.getEntryDate() != null
          && trade.getExitDate() != null
          && trade.getEntryPrice() > 0) {
        long days = ChronoUnit.DAYS.between(trade.getEntryDate(), trade.getExitDate());
        if (days > 0) {
          double dailyReturn =
              Math.pow(1 + (trade.getRealizedPnLPercentage() / 100.0), 1.0 / days) - 1;
          returns.add(dailyReturn);
        }
      }
    }

    if (returns.isEmpty()) {
      return 0.0;
    }

    // Calculate mean and standard deviation
    double mean = returns.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
    double variance =
        returns.stream().mapToDouble(r -> Math.pow(r - mean, 2)).average().orElse(0.0);
    double stdDev = Math.sqrt(variance);

    // Annualize
    double annualizedMean = mean * 252; // 252 trading days per year
    double annualizedStdDev = stdDev * Math.sqrt(252);

    return annualizedStdDev > 0 ? annualizedMean / annualizedStdDev : 0.0;
  }

  /**
   * Calculate average portfolio exposure.
   *
   * @param trades List of closed positions
   * @param initialCapital Initial capital
   * @return Average portfolio exposure percentage
   */
  private double calculatePortfolioExposure(List<PortfolioPosition> trades, double initialCapital) {

    if (trades.isEmpty() || initialCapital <= 0) {
      return 0.0;
    }

    double totalPositionValue =
        trades.stream().mapToDouble(t -> t.getEntryPrice() * t.getQuantity()).sum();

    return (totalPositionValue / (initialCapital * trades.size())) * 100.0;
  }

  /**
   * Compare multiple backtest results.
   *
   * @param results List of backtest results
   * @param startDate Backtest start date
   * @param endDate Backtest end date
   * @return Comparison report
   */
  public ComparisonReport compareResults(
      List<BacktestResult> results, LocalDate startDate, LocalDate endDate) {

    List<PerformanceMetrics> metricsList = new ArrayList<>();

    for (BacktestResult result : results) {
      PerformanceMetrics metrics = analyzePerformance(result, startDate, endDate);
      metricsList.add(metrics);
    }

    return ComparisonReport.builder()
        .startDate(startDate)
        .endDate(endDate)
        .metrics(metricsList)
        .build();
  }
}
