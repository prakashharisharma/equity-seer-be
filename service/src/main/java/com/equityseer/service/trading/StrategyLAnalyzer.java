package com.equityseer.service.trading;

import com.equityseer.config.StrategyLConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.entity.trading.StrategyLMatch;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.type.TimeFrame;
import com.equityseer.util.CompletedCandleSelector;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class StrategyLAnalyzer {

  private static final int YEARLY_FETCH = 40;
  private static final int QUARTERLY_FETCH = 40;
  private static final int MONTHLY_FETCH = 40;
  private static final int WEEKLY_FETCH = 80;

  private final StockOHLCVService stockOHLCVService;
  private final StrategyLEvaluator evaluator;

  public StrategyLMatch evaluate(String symbol, LocalDate asOf, StrategyLConfig config) {
    StrategyLConfig resolved = config == null ? StrategyLConfig.defaults() : config;
    LocalDate monthEnd = CompletedCandleSelector.completedMonthlyEnd(asOf);
    StrategyLMatch latest = evaluateMonth(symbol, asOf, monthEnd, resolved);
    if (latest.isMatched() || latest.getStatus() == com.equityseer.type.StrategyLStatus.PENDING) {
      return latest;
    }
    LocalDate previousMonth = YearMonth.from(monthEnd).minusMonths(1).atEndOfMonth();
    StrategyLMatch prior = evaluateMonth(symbol, asOf, previousMonth, resolved);
    if (prior.isHasSufficientData() && prior.getStatus() != null) {
      return prior;
    }
    return latest;
  }

  public StrategyLMatch evaluateMonth(
      String symbol, LocalDate asOf, LocalDate monthEnd, StrategyLConfig config) {
    List<StockOHLCV> yearly = load(symbol, TimeFrame.YEARLY, YEARLY_FETCH, monthEnd);
    List<StockOHLCV> quarterly = load(symbol, TimeFrame.QUARTERLY, QUARTERLY_FETCH, monthEnd);
    List<StockOHLCV> monthly = load(symbol, TimeFrame.MONTHLY, MONTHLY_FETCH, monthEnd);
    List<StockOHLCV> weekly =
        load(
            symbol,
            TimeFrame.WEEKLY,
            WEEKLY_FETCH,
            CompletedCandleSelector.completedWeeklyEnd(asOf));
    if (yearly.isEmpty() || quarterly.isEmpty() || monthly.isEmpty()) {
      return StrategyLMatch.insufficientData();
    }
    return evaluator.evaluateMonth(
        symbol, asOf, monthEnd, config, yearly, quarterly, monthly, weekly);
  }

  private List<StockOHLCV> load(String symbol, TimeFrame timeframe, int count, LocalDate asOf) {
    List<StockOHLCV> data = stockOHLCVService.get(symbol, timeframe, count, asOf);
    return data == null ? List.of() : data;
  }
}
