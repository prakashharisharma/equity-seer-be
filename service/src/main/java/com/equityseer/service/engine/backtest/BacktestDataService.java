package com.equityseer.service.engine.backtest;

import com.equityseer.config.engine.BacktestConfig;
import com.equityseer.config.engine.EngineConfig;
import com.equityseer.service.engine.series.PointInTimeSeries;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** Loads the universe schedule and full daily histories of every symbol it ever contains. */
@Slf4j
@Service
@RequiredArgsConstructor
public class BacktestDataService {

  private final UniverseService universeService;
  private final EngineMarketDataDao engineMarketDataDao;

  public BacktestDataSet load(EngineConfig config, BacktestConfig backtest) {
    UniverseSchedule universe =
        universeService.build(
            backtest.getStart(),
            backtest.getEnd(),
            config.getUniverse(),
            backtest.getMinRankingSessions());
    String benchmarkSymbol = config.getRegime().getBenchmarkSymbol();
    PointInTimeSeries benchmark =
        PointInTimeSeries.of(
            benchmarkSymbol, engineMarketDataDao.daily(benchmarkSymbol, backtest.getEnd()));
    Map<String, PointInTimeSeries> stocks = new ConcurrentHashMap<>();
    universe.allSymbols().parallelStream()
        .forEach(
            symbol ->
                stocks.put(
                    symbol,
                    PointInTimeSeries.of(
                        symbol, engineMarketDataDao.daily(symbol, backtest.getEnd()))));
    log.info(
        "Backtest data: {} rebalances, {} symbols, benchmark {} sessions",
        universe.rebalances().size(),
        stocks.size(),
        benchmark.dailyChronological().size());
    return new BacktestDataSet(universe, benchmark, stocks);
  }
}
