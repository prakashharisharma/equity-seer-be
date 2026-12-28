package com.equityseer.service.engine.portfolio;

import com.equityseer.config.engine.EngineConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.CostBreakdown;
import com.equityseer.modal.engine.ExitFill;
import com.equityseer.modal.engine.PositionState;
import com.equityseer.modal.engine.SimulationResult;
import com.equityseer.modal.engine.SizingDecision;
import com.equityseer.modal.engine.SizingRequest;
import com.equityseer.modal.engine.TradeFill;
import com.equityseer.modal.engine.TradeSignal;
import com.equityseer.modal.engine.WeeklyDecision;
import com.equityseer.service.engine.cost.TransactionCostModel;
import com.equityseer.service.engine.risk.PositionManager;
import com.equityseer.service.engine.risk.PositionSizingService;
import com.equityseer.service.engine.risk.SessionResult;
import com.equityseer.type.TimeFrame;
import com.equityseer.util.CandleAggregator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Day-by-day long-only portfolio simulation in cash equities.
 *
 * <p>Each trading day: signals from the previous weekly close are bought at this session's open
 * (best score first, sized against the previous close's equity), then every holding is run through
 * the session's stop and target checks. On the last trading day of a week the trailing stops are
 * updated from the completed weekly candle and the next week's signals are requested. Holdings left
 * at the end are sold at their last close. All fills include slippage and NSE delivery charges.
 */
@Service
@RequiredArgsConstructor
public class PortfolioSimulator {

  private final PositionSizingService positionSizingService;
  private final PositionManager positionManager;
  private final TransactionCostModel transactionCostModel;

  public SimulationResult run(
      SimulationMarket market,
      LocalDate start,
      LocalDate end,
      BigDecimal initialCapital,
      EngineConfig config) {
    PortfolioBook book = new PortfolioBook(initialCapital);
    List<LocalDate> days = market.tradingDays(start, end);
    WeeklyDecision pending = null;
    for (int i = 0; i < days.size(); i++) {
      LocalDate day = days.get(i);
      if (pending != null) {
        enterAll(book, market, pending, day, config);
        pending = null;
      }
      runSessions(book, market, day, config);
      book.record(day);
      boolean lastDay = i == days.size() - 1;
      LocalDate weekEnd = weekEnd(day);
      if (lastDay || weekEnd(days.get(i + 1)).isAfter(weekEnd)) {
        trail(book, market, weekEnd, config);
        if (!lastDay) {
          pending = market.weeklyDecision(weekEnd, book.heldSymbols());
        }
      }
    }
    if (!days.isEmpty()) {
      closeRemaining(book, days.getLast(), config);
    }
    return book.result(start, end, initialCapital);
  }

  static LocalDate weekEnd(LocalDate day) {
    return CandleAggregator.periodEnd(
        CandleAggregator.periodStart(day, TimeFrame.WEEKLY), TimeFrame.WEEKLY);
  }

  private void enterAll(
      PortfolioBook book,
      SimulationMarket market,
      WeeklyDecision decision,
      LocalDate day,
      EngineConfig config) {
    BigDecimal allocation =
        decision.regime() == null ? BigDecimal.ONE : decision.regime().maxInvestedAllocation();
    for (TradeSignal signal : decision.signals()) {
      String rejection = enter(book, market, signal, allocation, day, config);
      if (rejection != null) {
        book.skip(signal, day, rejection);
      }
    }
  }

  /** Buys the signal at this session's open; returns why not, or null when bought. */
  private String enter(
      PortfolioBook book,
      SimulationMarket market,
      TradeSignal signal,
      BigDecimal allocation,
      LocalDate day,
      EngineConfig config) {
    if (book.holds(signal.symbol())) {
      return "already held";
    }
    Optional<StockOHLCV> session = market.session(signal.symbol(), day);
    if (session.isEmpty()) {
      return "no session on " + day;
    }
    OptionalDouble open = positionManager.entryPrice(signal, session.get(), config.getRisk());
    if (open.isEmpty()) {
      return "opened at/below the stop or gapped above the entry limit";
    }
    BigDecimal fill = transactionCostModel.buyFillPrice(open.getAsDouble(), config.getCosts());
    String sector = market.sector(signal.symbol()).orElse(null);
    SizingDecision sizing =
        positionSizingService.size(
            new SizingRequest(
                book.equity(),
                book.cash(),
                fill,
                BigDecimal.valueOf(signal.stop().stop()),
                book.openRisk(),
                book.invested(),
                allocation,
                sector == null ? BigDecimal.ZERO : book.sectorValue(sector),
                book.size()),
            config.getRisk());
    if (!sizing.accepted()) {
      return String.join("; ", sizing.reasons());
    }
    long quantity = affordable(sizing.quantity(), fill, book.cash(), config);
    if (quantity <= 0) {
      return "insufficient cash after charges";
    }
    CostBreakdown charges = transactionCostModel.buy(fill, quantity, config.getCosts());
    PositionState state =
        positionManager.open(signal, day, fill.doubleValue(), quantity, config.getRisk());
    book.buy(
        new Holding(signal, sector, state, fill),
        new TradeFill(day, true, fill, quantity, charges.total(), null, false));
    return null;
  }

  private long affordable(long quantity, BigDecimal price, BigDecimal cash, EngineConfig config) {
    long affordable = quantity;
    while (affordable > 0) {
      CostBreakdown charges = transactionCostModel.buy(price, affordable, config.getCosts());
      if (charges.tradeValue().add(charges.total()).compareTo(cash) <= 0) {
        return affordable;
      }
      affordable--;
    }
    return 0;
  }

  private void runSessions(
      PortfolioBook book, SimulationMarket market, LocalDate day, EngineConfig config) {
    for (Holding holding : book.holdings()) {
      Optional<StockOHLCV> session = market.session(holding.symbol(), day);
      if (session.isEmpty()) {
        continue;
      }
      SessionResult result =
          positionManager.onSession(holding.state, session.get(), config.getRisk());
      for (ExitFill fill : result.fills()) {
        sell(book, holding, fill, config);
      }
      holding.state = result.position();
      holding.lastClose = session.get().getClose();
      if (!holding.state.isOpen()) {
        book.close(holding);
      }
    }
  }

  private void trail(
      PortfolioBook book, SimulationMarket market, LocalDate weekEnd, EngineConfig config) {
    for (Holding holding : book.holdings()) {
      market
          .weeklyIndicators(holding.symbol(), weekEnd)
          .ifPresent(
              week ->
                  holding.state =
                      positionManager.onWeekClose(holding.state, week, config.getRisk()));
    }
  }

  private void closeRemaining(PortfolioBook book, LocalDate day, EngineConfig config) {
    for (Holding holding : book.holdings()) {
      ExitFill fill =
          positionManager.closeAtEnd(holding.state, day, holding.lastClose.doubleValue());
      sell(book, holding, fill, config);
      holding.state = holding.state.afterSale(fill.quantity(), false);
      book.close(holding);
    }
    book.record(day);
  }

  private void sell(PortfolioBook book, Holding holding, ExitFill fill, EngineConfig config) {
    BigDecimal price = transactionCostModel.sellFillPrice(fill.price(), config.getCosts());
    CostBreakdown charges = transactionCostModel.sell(price, fill.quantity(), config.getCosts());
    book.sell(
        holding,
        new TradeFill(
            fill.date(),
            false,
            price,
            fill.quantity(),
            charges.total(),
            fill.reason(),
            fill.gapped()));
  }
}
