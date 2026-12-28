package com.equityseer.config;

import java.util.LinkedHashMap;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class StrategyLConfig {

  @Builder.Default private String version = "1.0";
  @Builder.Default private int yearlyEmaFast = 5;
  @Builder.Default private int yearlyEmaSlow = 20;
  @Builder.Default private int quarterlyEmaFast = 5;
  @Builder.Default private int quarterlyEmaMid = 10;
  @Builder.Default private int quarterlyEmaSlow = 20;
  @Builder.Default private int quarterlyAdxPeriod = 14;
  @Builder.Default private double quarterlyAdxThreshold = 20.0;
  @Builder.Default private boolean useAdxFilter = true;
  @Builder.Default private int monthlyEmaFast = 5;
  @Builder.Default private int monthlyEmaSlow = 20;
  @Builder.Default private double monthlyMinEmaSeparation = 1.0;
  @Builder.Default private double monthlyMaxUpperWickRatio = 0.20;
  @Builder.Default private boolean requireSlopeReversal = false;
  @Builder.Default private boolean requireStrongBullishCandle = false;
  @Builder.Default private int weeklyEmaPeriod = 5;
  @Builder.Default private int weeklyAtrPeriod = 14;
  @Builder.Default private double initialStopAtrMultiplier = 2.0;
  @Builder.Default private double trailingStopAtrMultiplier = 3.0;
  @Builder.Default private int signalExpiryWeeks = 4;
  @Builder.Default private boolean pyramidingEnabled = false;
  @Builder.Default private double riskPercentage = 0.01;
  @Builder.Default private double maxAllocationPerStockPct = 0.10;
  @Builder.Default private double maxAggregateExposurePct = 1.0;
  @Builder.Default private int maxHoldings = 20;
  @Builder.Default private double initialCapital = 1_000_000.0;
  @Builder.Default private double brokerageRate = 0.0003;
  @Builder.Default private double sttRate = 0.001;
  @Builder.Default private double exchangeRate = 0.0000325;
  @Builder.Default private double gstRate = 0.18;
  @Builder.Default private double sebiRate = 0.000001;
  @Builder.Default private double stampDutyRate = 0.00015;
  @Builder.Default private double slippageRate = 0.0005;

  public static StrategyLConfig defaults() {
    return StrategyLConfig.builder().build();
  }

  public StrategyLConfig override(Map<String, String> values) {
    if (values == null || values.isEmpty()) {
      return this;
    }
    StrategyLConfig next = toBuilder().build();
    values.forEach((key, value) -> apply(next, key, value));
    return next;
  }

  public Map<String, String> snapshot() {
    Map<String, String> values = new LinkedHashMap<>();
    values.put("version", version);
    values.put("yearlyEmaFast", String.valueOf(yearlyEmaFast));
    values.put("yearlyEmaSlow", String.valueOf(yearlyEmaSlow));
    values.put("quarterlyEmaFast", String.valueOf(quarterlyEmaFast));
    values.put("quarterlyEmaMid", String.valueOf(quarterlyEmaMid));
    values.put("quarterlyEmaSlow", String.valueOf(quarterlyEmaSlow));
    values.put("quarterlyAdxPeriod", String.valueOf(quarterlyAdxPeriod));
    values.put("quarterlyAdxThreshold", String.valueOf(quarterlyAdxThreshold));
    values.put("useAdxFilter", String.valueOf(useAdxFilter));
    values.put("monthlyEmaFast", String.valueOf(monthlyEmaFast));
    values.put("monthlyEmaSlow", String.valueOf(monthlyEmaSlow));
    values.put("monthlyMinEmaSeparation", String.valueOf(monthlyMinEmaSeparation));
    values.put("monthlyMaxUpperWickRatio", String.valueOf(monthlyMaxUpperWickRatio));
    values.put("requireSlopeReversal", String.valueOf(requireSlopeReversal));
    values.put("requireStrongBullishCandle", String.valueOf(requireStrongBullishCandle));
    values.put("weeklyEmaPeriod", String.valueOf(weeklyEmaPeriod));
    values.put("weeklyAtrPeriod", String.valueOf(weeklyAtrPeriod));
    values.put("initialStopAtrMultiplier", String.valueOf(initialStopAtrMultiplier));
    values.put("trailingStopAtrMultiplier", String.valueOf(trailingStopAtrMultiplier));
    values.put("signalExpiryWeeks", String.valueOf(signalExpiryWeeks));
    values.put("riskPercentage", String.valueOf(riskPercentage));
    return values;
  }

  private static void apply(StrategyLConfig config, String key, String value) {
    if (key == null || value == null) {
      return;
    }
    switch (key) {
      case "version" -> config.version = value;
      case "yearlyEmaFast" -> config.yearlyEmaFast = Integer.parseInt(value);
      case "yearlyEmaSlow" -> config.yearlyEmaSlow = Integer.parseInt(value);
      case "quarterlyEmaFast" -> config.quarterlyEmaFast = Integer.parseInt(value);
      case "quarterlyEmaMid" -> config.quarterlyEmaMid = Integer.parseInt(value);
      case "quarterlyEmaSlow" -> config.quarterlyEmaSlow = Integer.parseInt(value);
      case "quarterlyAdxPeriod" -> config.quarterlyAdxPeriod = Integer.parseInt(value);
      case "quarterlyAdxThreshold" -> config.quarterlyAdxThreshold = Double.parseDouble(value);
      case "useAdxFilter" -> config.useAdxFilter = Boolean.parseBoolean(value);
      case "monthlyEmaFast" -> config.monthlyEmaFast = Integer.parseInt(value);
      case "monthlyEmaSlow" -> config.monthlyEmaSlow = Integer.parseInt(value);
      case "monthlyMinEmaSeparation" -> config.monthlyMinEmaSeparation = Double.parseDouble(value);
      case "monthlyMaxUpperWickRatio" ->
          config.monthlyMaxUpperWickRatio = Double.parseDouble(value);
      case "requireSlopeReversal" -> config.requireSlopeReversal = Boolean.parseBoolean(value);
      case "requireStrongBullishCandle" ->
          config.requireStrongBullishCandle = Boolean.parseBoolean(value);
      case "weeklyEmaPeriod" -> config.weeklyEmaPeriod = Integer.parseInt(value);
      case "weeklyAtrPeriod" -> config.weeklyAtrPeriod = Integer.parseInt(value);
      case "initialStopAtrMultiplier" ->
          config.initialStopAtrMultiplier = Double.parseDouble(value);
      case "trailingStopAtrMultiplier" ->
          config.trailingStopAtrMultiplier = Double.parseDouble(value);
      case "signalExpiryWeeks" -> config.signalExpiryWeeks = Integer.parseInt(value);
      case "pyramidingEnabled" -> config.pyramidingEnabled = Boolean.parseBoolean(value);
      case "riskPercentage" -> config.riskPercentage = Double.parseDouble(value);
      case "maxAllocationPerStockPct" ->
          config.maxAllocationPerStockPct = Double.parseDouble(value);
      case "maxAggregateExposurePct" -> config.maxAggregateExposurePct = Double.parseDouble(value);
      case "maxHoldings" -> config.maxHoldings = Integer.parseInt(value);
      case "initialCapital" -> config.initialCapital = Double.parseDouble(value);
      case "slippageRate" -> config.slippageRate = Double.parseDouble(value);
      default -> {
        // Unknown keys are ignored so older snapshots remain readable.
      }
    }
  }
}
