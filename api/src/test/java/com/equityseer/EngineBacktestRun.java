package com.equityseer;

import com.equityseer.config.engine.BacktestConfig;
import com.equityseer.config.engine.EngineConfig;
import com.equityseer.modal.engine.BacktestReport;
import com.equityseer.service.engine.backtest.BacktestDataSet;
import com.equityseer.service.engine.backtest.BacktestReportWriter;
import com.equityseer.service.engine.backtest.BacktestService;
import com.equityseer.service.engine.backtest.ParameterSet;
import com.equityseer.service.engine.backtest.SignalFunnel;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

/**
 * Real-data engine backtest against the configured database; writes the report to
 * ENGINE_BACKTEST_OUT (default /tmp/engine-backtest). Run with ENGINE_BACKTEST=true.
 */
@EnabledIfEnvironmentVariable(named = "ENGINE_BACKTEST", matches = "true")
@SpringBootTest(
    classes = EngineBacktestRun.Config.class,
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties = {
      "spring.main.web-application-type=none",
      "spring.jpa.hibernate.ddl-auto=none",
      "spring.jpa.properties.hibernate.hbm2ddl.auto=none",
      "spring.jpa.show-sql=false",
      "spring.jpa.hibernate.show_sql=false",
      "spring.datasource.hikari.maximum-pool-size=12"
    })
class EngineBacktestRun {

  @SpringBootConfiguration
  @EnableAutoConfiguration
  @ComponentScan(
      basePackages = "com.equityseer",
      excludeFilters =
          @ComponentScan.Filter(
              type = FilterType.ASSIGNABLE_TYPE,
              classes = {AppRunner.class, ApiApplication.class}))
  static class Config {}

  @Autowired private BacktestService backtestService;

  @Test
  void run() {
    Instant started = Instant.now();
    EngineConfig base = EngineConfig.builder().build();
    BacktestConfig backtest = BacktestConfig.builder().build();
    BacktestDataSet data = backtestService.load(base, backtest);
    BacktestReport report =
        backtestService.fullReport(data, base, backtest, ParameterSet.standardGrid());
    SignalFunnel funnel =
        backtestService.funnel(data, base, ParameterSet.defaults(), report.defaultRuns().getLast());
    String out = System.getenv().getOrDefault("ENGINE_BACKTEST_OUT", "/tmp/engine-backtest");
    BacktestReportWriter.write(
        report,
        funnel,
        Path.of(out),
        List.of(
            "Window "
                + backtest.getStart()
                + " .. "
                + backtest.getEnd()
                + "; validation from "
                + backtest.getValidationStart()
                + "; test from "
                + backtest.getTestStart(),
            "Universe: top "
                + base.getUniverse().getUniverseSize()
                + " by "
                + base.getUniverse().getTurnoverRankingLookbackMonths()
                + "-month traded value, rebalanced every "
                + base.getUniverse().getRebalanceEveryMonths()
                + " months; "
                + data.stockCount()
                + " distinct symbols",
            "Benchmark / regime: " + base.getRegime().getBenchmarkSymbol(),
            "Initial capital " + backtest.getInitialCapital().toPlainString(),
            "Runtime " + Duration.between(started, Instant.now()).toSeconds() + " s"));
  }
}
