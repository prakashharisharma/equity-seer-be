package com.equityseer.service.engine.backtest;

import com.equityseer.entity.stock.StockOHLCV;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Read-only bulk queries for the backtest; candles are returned as detached objects. */
@Repository
@RequiredArgsConstructor
public class EngineMarketDataDao {

  /** ETFs, index funds and SME-platform listings are not part of the equity universe. */
  private static final String TRADABLE_EQUITY =
      "s.series IN ('EQ', 'BE') AND s.symbol !~ 'BEES$'"
          + " AND s.name !~* '(ETF|\\mAMC\\M|\\mMF\\M|MUTUAL FUND|INDEX FUND)'";

  private final JdbcTemplate jdbcTemplate;

  /** Daily candles of {@code symbol} up to and including {@code to}, in date order. */
  public List<StockOHLCV> daily(String symbol, LocalDate to) {
    return jdbcTemplate.query(
        "SELECT symbol, date, open, high, low, close, volume FROM stock_ohlcvs"
            + " WHERE symbol = ? AND date <= ? ORDER BY date",
        (rs, row) -> candle(rs),
        symbol,
        Date.valueOf(to));
  }

  /**
   * Symbols ranked by traded value (close x volume) over [from, toExclusive), highest first, among
   * tradable equities with at least {@code minSessions} sessions in the window.
   */
  public List<String> topByTurnover(
      LocalDate from, LocalDate toExclusive, int size, int minSessions) {
    return jdbcTemplate.queryForList(
        "SELECT o.symbol FROM stock_ohlcvs o JOIN stocks s ON s.symbol = o.symbol"
            + " WHERE o.date >= ? AND o.date < ? AND "
            + TRADABLE_EQUITY
            + " GROUP BY o.symbol HAVING COUNT(*) >= ?"
            + " ORDER BY SUM(o.close * o.volume) DESC LIMIT ?",
        String.class,
        Date.valueOf(from),
        Date.valueOf(toExclusive),
        minSessions,
        size);
  }

  private static StockOHLCV candle(ResultSet rs) throws SQLException {
    StockOHLCV candle = new StockOHLCV();
    candle.setSymbol(rs.getString("symbol"));
    candle.setDate(rs.getDate("date").toLocalDate());
    candle.setOpen(decimal(rs, "open"));
    candle.setHigh(decimal(rs, "high"));
    candle.setLow(decimal(rs, "low"));
    candle.setClose(decimal(rs, "close"));
    long volume = rs.getLong("volume");
    candle.setVolume(rs.wasNull() ? null : volume);
    return candle;
  }

  private static BigDecimal decimal(ResultSet rs, String column) throws SQLException {
    return rs.getBigDecimal(column);
  }
}
