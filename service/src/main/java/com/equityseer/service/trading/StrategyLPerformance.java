package com.equityseer.service.trading;

import com.equityseer.config.StrategyLConfig;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class StrategyLPerformance {

  private StrategyLPerformance() {}

  static StrategyLBacktestResult summarize(
      String experiment, StrategyLConfig config, StrategyLBacktestEngine.Portfolio portfolio) {
    List<StrategyLTrade> trades = portfolio.trades();
    List<StrategyLTrade> wins = trades.stream().filter(trade -> trade.getPnl() > 0).toList();
    List<StrategyLTrade> losses = trades.stream().filter(trade -> trade.getPnl() <= 0).toList();
    double grossProfit = wins.stream().mapToDouble(StrategyLTrade::getPnl).sum();
    double grossLoss = Math.abs(losses.stream().mapToDouble(StrategyLTrade::getPnl).sum());
    double initial = portfolio.initial();
    double ending = portfolio.finalEquity();
    return StrategyLBacktestResult.builder()
        .experiment(experiment)
        .config(config.snapshot())
        .initialCapital(initial)
        .finalCapital(ending)
        .totalReturn(initial == 0.0 ? 0.0 : (ending - initial) / initial)
        .cagr(cagr(initial, ending, portfolio.curve()))
        .maxDrawdown(maxDrawdown(portfolio.curve()))
        .sharpe(sharpe(portfolio.curve(), false))
        .sortino(sharpe(portfolio.curve(), true))
        .profitFactor(
            grossLoss == 0.0
                ? (grossProfit > 0.0 ? Double.POSITIVE_INFINITY : 0.0)
                : grossProfit / grossLoss)
        .winRate(trades.isEmpty() ? 0.0 : (double) wins.size() / trades.size())
        .totalTrades(trades.size())
        .winningTrades(wins.size())
        .losingTrades(losses.size())
        .averageWin(average(wins))
        .averageLoss(average(losses))
        .averageHoldingDays(
            trades.stream().mapToInt(StrategyLTrade::getHoldingDays).average().orElse(0.0))
        .maxConsecutiveLosses(maxLossStreak(trades))
        .averageRiskReward(riskReward(wins, losses))
        .realizedTargets(targets(trades, false))
        .excursionTargets(targets(trades, true))
        .maxConcurrentPositions(portfolio.maxConcurrent())
        .averageExposure(portfolio.averageExposure())
        .trades(trades)
        .equityCurve(portfolio.curve())
        .build();
  }

  private static double average(List<StrategyLTrade> trades) {
    return trades.stream().mapToDouble(StrategyLTrade::getReturnPct).average().orElse(0.0);
  }

  private static double riskReward(List<StrategyLTrade> wins, List<StrategyLTrade> losses) {
    double loss = Math.abs(average(losses));
    return loss == 0.0 ? 0.0 : average(wins) / loss;
  }

  private static Map<String, Double> targets(List<StrategyLTrade> trades, boolean excursion) {
    Map<String, Double> result = new LinkedHashMap<>();
    for (int target : List.of(10, 20, 30, 40, 50)) {
      long hits =
          trades.stream()
              .filter(
                  trade ->
                      (excursion ? trade.getMaxFavorablePct() : trade.getReturnPct()) >= target)
              .count();
      result.put(target + "%", trades.isEmpty() ? 0.0 : (double) hits / trades.size());
    }
    return result;
  }

  private static int maxLossStreak(List<StrategyLTrade> trades) {
    int best = 0;
    int current = 0;
    for (StrategyLTrade trade : trades) {
      current = trade.getPnl() <= 0 ? current + 1 : 0;
      best = Math.max(best, current);
    }
    return best;
  }

  private static double cagr(double start, double end, List<double[]> curve) {
    if (start <= 0.0 || curve.size() < 2) {
      return 0.0;
    }
    double years = (curve.get(curve.size() - 1)[0] - curve.get(0)[0]) / 365.25;
    return years <= 0.0 ? 0.0 : Math.pow(end / start, 1.0 / years) - 1.0;
  }

  private static double maxDrawdown(List<double[]> curve) {
    double peak = 0.0;
    double drawdown = 0.0;
    for (double[] point : curve) {
      peak = Math.max(peak, point[1]);
      if (peak > 0.0) {
        drawdown = Math.max(drawdown, (peak - point[1]) / peak);
      }
    }
    return drawdown;
  }

  private static double sharpe(List<double[]> curve, boolean downsideOnly) {
    if (curve.size() < 3) {
      return 0.0;
    }
    double sum = 0.0;
    double sumSq = 0.0;
    int count = 0;
    for (int i = 1; i < curve.size(); i++) {
      double previous = curve.get(i - 1)[1];
      if (previous <= 0.0) {
        continue;
      }
      double ret = curve.get(i)[1] / previous - 1.0;
      if (downsideOnly && ret > 0.0) {
        ret = 0.0;
      }
      sum += ret;
      sumSq += ret * ret;
      count++;
    }
    if (count < 2) {
      return 0.0;
    }
    double mean = sum / count;
    double variance = sumSq / count - mean * mean;
    return variance <= 0.0 ? 0.0 : mean / Math.sqrt(variance) * Math.sqrt(252.0);
  }
}
