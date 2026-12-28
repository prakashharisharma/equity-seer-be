package com.equityseer.service.trading;

import com.equityseer.config.StrategyLConfig;
import com.equityseer.entity.stock.Stock;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.service.StockService;
import com.equityseer.service.stock.StockOHLCVService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class StrategyLBacktestService {

  private final StockService stockService;
  private final StockOHLCVService stockOHLCVService;
  private final StrategyLBacktestEngine backtestEngine;
  private final StrategyLExperimentFactory experimentFactory;

  public List<StrategyLBacktestResult> runExperiments(LocalDate from, LocalDate to, Path outputDir)
      throws Exception {
    List<String> symbols = universe();
    List<StockOHLCV> benchmark =
        stockOHLCVService.findBySymbolAndDateRange("NIFTYBEES", from.minusDays(10), to);
    Files.createDirectories(outputDir);
    List<StrategyLBacktestResult> results = new ArrayList<>();
    StrategyLConfig config = experimentFactory.experiments().get("E1");
    StrategyLBacktestResult result = backtestEngine.run("E1", symbols, from, to, config, benchmark);
    write(outputDir, result);
    results.add(result);
    return results;
  }

  private List<String> universe() {
    List<String> symbols = new ArrayList<>();
    for (Stock stock : stockService.list()) {
      if ("EQ".equals(stock.getSeries())
          && !StrategyWAnalyzer.etfLike(stock.getSymbol(), stock.getName())) {
        symbols.add(stock.getSymbol());
      }
    }
    return symbols;
  }

  private static void write(Path outputDir, StrategyLBacktestResult result) throws Exception {
    Path trades = outputDir.resolve(result.getExperiment() + "-trades.csv");
    StringBuilder csv = new StringBuilder();
    csv.append(
        "symbol,signalMonth,confirmationWeek,entryDate,exitDate,entry,exit,qty,pnl,returnPct,mfe,reason\n");
    for (StrategyLTrade trade : result.getTrades()) {
      csv.append(trade.getSymbol())
          .append(',')
          .append(trade.getSignalMonth())
          .append(',')
          .append(trade.getConfirmationWeek())
          .append(',')
          .append(trade.getEntryDate())
          .append(',')
          .append(trade.getExitDate())
          .append(',')
          .append(trade.getEntryPrice())
          .append(',')
          .append(trade.getExitPrice())
          .append(',')
          .append(trade.getQuantity())
          .append(',')
          .append(trade.getPnl())
          .append(',')
          .append(trade.getReturnPct())
          .append(',')
          .append(trade.getMaxFavorablePct())
          .append(',')
          .append(trade.getExitReason())
          .append('\n');
    }
    Files.writeString(trades, csv.toString());
    Files.writeString(
        outputDir.resolve(result.getExperiment() + "-config.txt"), result.getConfig().toString());
    StringBuilder equity = new StringBuilder("date,equity\n");
    for (double[] point : result.getEquityCurve()) {
      equity
          .append(java.time.LocalDate.ofEpochDay((long) point[0]))
          .append(',')
          .append(point[1])
          .append('\n');
    }
    Files.writeString(outputDir.resolve(result.getExperiment() + "-equity.csv"), equity.toString());
  }
}
