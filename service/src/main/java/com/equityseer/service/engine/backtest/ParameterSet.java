package com.equityseer.service.engine.backtest;

import com.equityseer.config.engine.EngineConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Named variation of the engine settings tried during selection. Variations must leave the analysis
 * settings alone (see {@link BacktestDataSet}).
 */
public record ParameterSet(String name, UnaryOperator<EngineConfig> modifier) {

  public EngineConfig apply(EngineConfig base) {
    return modifier.apply(base);
  }

  public static ParameterSet defaults() {
    return new ParameterSet("default", UnaryOperator.identity());
  }

  /**
   * Minimum reward/risk to the nearest resistance x trailing-stop ATR multiple x relative-strength
   * requirement: 18 combinations around the defaults.
   */
  public static List<ParameterSet> standardGrid() {
    List<ParameterSet> grid = new ArrayList<>();
    for (double rewardRisk : new double[] {1.0, 1.5, 2.0}) {
      for (double trailing : new double[] {2.5, 3.0, 3.5}) {
        for (boolean relativeStrength : new boolean[] {false, true}) {
          grid.add(
              new ParameterSet(
                  String.format("rr%.1f-trail%.1f-rs%s", rewardRisk, trailing, relativeStrength),
                  base ->
                      base.toBuilder()
                          .entry(
                              base.getEntry().toBuilder()
                                  .minRewardToRisk(rewardRisk)
                                  .requireRelativeStrength(relativeStrength)
                                  .build())
                          .risk(base.getRisk().toBuilder().trailingAtrMultiple(trailing).build())
                          .build()));
        }
      }
    }
    return grid;
  }
}
