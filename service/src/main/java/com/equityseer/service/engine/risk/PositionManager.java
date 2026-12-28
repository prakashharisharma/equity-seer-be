package com.equityseer.service.engine.risk;

import com.equityseer.config.engine.RiskConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.ExitFill;
import com.equityseer.modal.engine.IndicatorValues;
import com.equityseer.modal.engine.PositionState;
import com.equityseer.modal.engine.TradeSignal;
import com.equityseer.type.engine.ExitReason;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import org.springframework.stereotype.Service;

/**
 * Entry fills and exit rules for long positions.
 *
 * <p>The stop in force during a week is the one known at the previous weekly close; it is checked
 * against each session's low and fills at the stop, or at the open when the session gaps below it.
 * Part of the position is sold at the R-multiple target (at the open if it gaps above). When a
 * session touches both the stop and the target the stop is assumed to come first. At each weekly
 * close the stop is raised to the highest weekly close since entry minus a multiple of weekly ATR,
 * and to the entry price after the partial sale when break-even is enabled; it never moves down.
 */
@Service
public class PositionManager {

  private static final double EPSILON = 1e-9;

  /**
   * Next-session open, or empty when it opens at/below the stop or gaps too far above the signal.
   */
  public OptionalDouble entryPrice(TradeSignal signal, StockOHLCV nextSession, RiskConfig config) {
    double open = nextSession.getOpen().doubleValue();
    double maxOpen = signal.referencePrice() * (1 + config.getMaxEntryGapPct() / 100.0);
    if (open <= signal.stop().stop() || open > maxOpen) {
      return OptionalDouble.empty();
    }
    return OptionalDouble.of(open);
  }

  public PositionState open(
      TradeSignal signal, LocalDate date, double fillPrice, long quantity, RiskConfig config) {
    double stop = signal.stop().stop();
    double target = fillPrice + config.getPartialBookingR() * (fillPrice - stop);
    return new PositionState(
        signal.symbol(),
        signal.strategy(),
        date,
        fillPrice,
        stop,
        stop,
        target,
        quantity,
        quantity,
        false,
        fillPrice);
  }

  public SessionResult onSession(PositionState position, StockOHLCV session, RiskConfig config) {
    LocalDate date = session.getDate();
    double open = session.getOpen().doubleValue();
    List<ExitFill> fills = new ArrayList<>();
    if (open <= position.stop()) {
      fills.add(new ExitFill(date, open, position.quantity(), stopReason(position), true));
      return new SessionResult(position.afterSale(position.quantity(), false), fills);
    }
    PositionState current = position;
    long partial = partialQuantity(current, config);
    if (partial > 0 && open >= current.targetPrice()) {
      fills.add(new ExitFill(date, open, partial, ExitReason.PARTIAL_PROFIT, true));
      current = current.afterSale(partial, true);
    }
    if (session.getLow().doubleValue() <= current.stop()) {
      fills.add(new ExitFill(date, current.stop(), current.quantity(), stopReason(current), false));
      return new SessionResult(current.afterSale(current.quantity(), false), fills);
    }
    partial = partialQuantity(current, config);
    if (partial > 0 && session.getHigh().doubleValue() >= current.targetPrice()) {
      fills.add(
          new ExitFill(date, current.targetPrice(), partial, ExitReason.PARTIAL_PROFIT, false));
      current = current.afterSale(partial, true);
    }
    return new SessionResult(current, fills);
  }

  /** Stop for the coming week, from this completed weekly candle and its ATR. */
  public PositionState onWeekClose(
      PositionState position, IndicatorValues week, RiskConfig config) {
    double highest = Math.max(position.highestWeeklyClose(), week.close());
    double stop = position.stop();
    if (week.atr() != null) {
      stop = Math.max(stop, highest - config.getTrailingAtrMultiple() * week.atr());
    }
    if (position.partialTaken() && config.isBreakevenAfterPartial()) {
      stop = Math.max(stop, position.entryPrice());
    }
    return position.withStop(stop, highest);
  }

  public ExitFill closeAtEnd(PositionState position, LocalDate date, double price) {
    return new ExitFill(date, price, position.quantity(), ExitReason.END_OF_DATA, false);
  }

  /** Shares to sell at the target, or 0 once taken or when the sale would close the position. */
  static long partialQuantity(PositionState position, RiskConfig config) {
    if (position.partialTaken()) {
      return 0;
    }
    long quantity =
        BigDecimal.valueOf(position.initialQuantity())
            .multiply(config.getPartialBookingFraction())
            .setScale(0, RoundingMode.FLOOR)
            .longValue();
    return quantity > 0 && quantity < position.quantity() ? quantity : 0;
  }

  static ExitReason stopReason(PositionState position) {
    if (position.stop() <= position.initialStop() + EPSILON) {
      return ExitReason.INITIAL_STOP;
    }
    if (Math.abs(position.stop() - position.entryPrice()) <= EPSILON) {
      return ExitReason.BREAKEVEN_STOP;
    }
    return ExitReason.TRAILING_STOP;
  }
}
