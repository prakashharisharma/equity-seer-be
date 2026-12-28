package com.equityseer.service.engine.portfolio;

import static com.equityseer.service.engine.EngineTestData.candle;
import static com.equityseer.service.engine.EngineTestData.week;
import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.config.engine.EngineConfig;
import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.engine.ClosedTrade;
import com.equityseer.modal.engine.IndicatorValues;
import com.equityseer.modal.engine.RegimeAssessment;
import com.equityseer.modal.engine.SignalScore;
import com.equityseer.modal.engine.SimulationResult;
import com.equityseer.modal.engine.SkippedSignal;
import com.equityseer.modal.engine.StopDecision;
import com.equityseer.modal.engine.TradeFill;
import com.equityseer.modal.engine.TradeSignal;
import com.equityseer.modal.engine.WeeklyDecision;
import com.equityseer.service.engine.cost.TransactionCostModel;
import com.equityseer.service.engine.risk.PositionManager;
import com.equityseer.service.engine.risk.PositionSizingService;
import com.equityseer.type.engine.EntryStrategy;
import com.equityseer.type.engine.ExitReason;
import com.equityseer.type.engine.MarketRegime;
import com.equityseer.type.engine.TradeDirection;
import com.equityseer.type.engine.TrendDirection;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PortfolioSimulatorTest {

  private static final LocalDate START = LocalDate.of(2026, 6, 1);
  private static final LocalDate END = LocalDate.of(2026, 6, 19);
  private static final LocalDate FIRST_CLOSE = LocalDate.of(2026, 6, 7);
  private static final BigDecimal CAPITAL = new BigDecimal("1000000");

  private final PortfolioSimulator simulator =
      new PortfolioSimulator(
          new PositionSizingService(), new PositionManager(), new TransactionCostModel());
  private final EngineConfig config = EngineConfig.defaults();

  @Test
  void entryPartialAtTwoRThenTrailingStopWithCashReconciling() {
    FakeMarket market = new FakeMarket();
    market.decision(FIRST_CLOSE, null, signal("AAA", 80));
    market.days("AAA", "2026-06-08", 100, 102, 98, 101);
    market.days("AAA", "2026-06-09", 101, 125, 100, 122);
    market.days("AAA", "2026-06-10", 122, 123, 119, 120);
    market.days("AAA", "2026-06-15", 120, 121, 110, 112);
    market.days("AAA", "2026-06-16", 112, 113, 104, 106);
    market.weekly(
        "AAA",
        LocalDate.of(2026, 6, 14),
        week(LocalDate.of(2026, 6, 8), 100, 125, 98, 120, null, null, 5, 60, 1));

    SimulationResult result = simulator.run(market, START, END, CAPITAL, config);

    assertThat(result.trades()).hasSize(1);
    ClosedTrade trade = result.trades().get(0);
    assertThat(trade.quantity()).isEqualTo(990);
    assertThat(trade.entryPrice()).isEqualByComparingTo("100.1");
    assertThat(trade.fills())
        .extracting(TradeFill::reason)
        .containsExactly(null, ExitReason.PARTIAL_PROFIT, ExitReason.TRAILING_STOP);
    assertThat(trade.fills().get(2).price()).isEqualByComparingTo("104.895");
    assertThat(trade.exitReason()).isEqualTo(ExitReason.TRAILING_STOP);
    assertThat(trade.netPnl()).isPositive();
    assertThat(trade.rMultiple()).isPositive();
    assertThat(result.finalEquity()).isEqualByComparingTo(CAPITAL.add(trade.netPnl()));
    assertThat(result.totalCosts()).isEqualByComparingTo(trade.costs());
    assertThat(result.equityCurve()).hasSize(15);
  }

  @Test
  void signalsAreSkippedWithReasons() {
    FakeMarket market = new FakeMarket();
    market.decision(
        FIRST_CLOSE,
        null,
        signal("AAA", 90),
        signal("AAA", 85),
        signal("BBB", 80),
        signal("CCC", 70));
    market.days("AAA", "2026-06-08", 100, 102, 98, 101);
    market.days("CCC", "2026-06-08", 110, 111, 108, 109);

    SimulationResult result = simulator.run(market, START, END, CAPITAL, config);

    assertThat(result.skippedSignals())
        .extracting(SkippedSignal::symbol, SkippedSignal::reason)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("AAA", "already held"),
            org.assertj.core.groups.Tuple.tuple("BBB", "no session on 2026-06-08"),
            org.assertj.core.groups.Tuple.tuple(
                "CCC", "opened at/below the stop or gapped above the entry limit"));
  }

  @Test
  void regimeCapLimitsInvestedValue() {
    FakeMarket market = new FakeMarket();
    market.decision(FIRST_CLOSE, regime(new BigDecimal("0.05")), signal("AAA", 80));
    market.days("AAA", "2026-06-08", 100, 102, 98, 101);

    SimulationResult result = simulator.run(market, START, END, CAPITAL, config);

    assertThat(result.trades().get(0).quantity()).isEqualTo(499);
  }

  @Test
  void openPositionIsClosedAtLastCloseWhenDataEnds() {
    FakeMarket market = new FakeMarket();
    market.decision(FIRST_CLOSE, null, signal("AAA", 80));
    market.days("AAA", "2026-06-08", 100, 102, 98, 101);
    market.days("AAA", "2026-06-12", 101, 104, 100, 103);

    SimulationResult result = simulator.run(market, START, END, CAPITAL, config);

    ClosedTrade trade = result.trades().get(0);
    assertThat(trade.exitReason()).isEqualTo(ExitReason.END_OF_DATA);
    assertThat(trade.exitDate()).isEqualTo(END);
    assertThat(trade.fills().getLast().price()).isEqualByComparingTo("102.897");
    assertThat(result.equityCurve().getLast().openPositions()).isZero();
    assertThat(result.finalEquity()).isEqualByComparingTo(CAPITAL.add(trade.netPnl()));
  }

  private static TradeSignal signal(String symbol, double score) {
    return new TradeSignal(
        symbol,
        FIRST_CLOSE.minusDays(6),
        FIRST_CLOSE,
        EntryStrategy.BREAKOUT,
        TradeDirection.LONG,
        100,
        new StopDecision(100, 92, 91, 4, 90, "structural", null),
        120,
        null,
        null,
        null,
        null,
        new SignalScore(1, 1, 1, 1, 1, 1, score, List.of()),
        List.of());
  }

  private static RegimeAssessment regime(BigDecimal allocation) {
    return new RegimeAssessment(
        "NIFTYBEES",
        FIRST_CLOSE,
        MarketRegime.STRONG_BEARISH,
        allocation,
        TrendDirection.BEARISH,
        TrendDirection.BEARISH,
        TrendDirection.BEARISH,
        -3,
        30.0,
        5.0,
        List.of());
  }

  private static final class FakeMarket implements SimulationMarket {

    private final Map<String, Map<LocalDate, StockOHLCV>> sessions = new HashMap<>();
    private final Map<String, Map<LocalDate, IndicatorValues>> weeks = new HashMap<>();
    private final Map<LocalDate, WeeklyDecision> decisions = new HashMap<>();

    void days(String symbol, String date, double open, double high, double low, double close) {
      LocalDate day = LocalDate.parse(date);
      sessions
          .computeIfAbsent(symbol, ignored -> new HashMap<>())
          .put(day, candle(day, open, high, low, close, 1000));
    }

    void weekly(String symbol, LocalDate asOf, IndicatorValues values) {
      weeks.computeIfAbsent(symbol, ignored -> new HashMap<>()).put(asOf, values);
    }

    void decision(LocalDate asOf, RegimeAssessment regime, TradeSignal... signals) {
      decisions.put(asOf, new WeeklyDecision(asOf, regime, List.of(signals)));
    }

    @Override
    public List<LocalDate> tradingDays(LocalDate from, LocalDate to) {
      List<LocalDate> days = new ArrayList<>();
      for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
        if (day.getDayOfWeek() != DayOfWeek.SATURDAY && day.getDayOfWeek() != DayOfWeek.SUNDAY) {
          days.add(day);
        }
      }
      return days;
    }

    @Override
    public Optional<StockOHLCV> session(String symbol, LocalDate date) {
      return Optional.ofNullable(sessions.getOrDefault(symbol, Map.of()).get(date));
    }

    @Override
    public WeeklyDecision weeklyDecision(LocalDate asOf, Set<String> heldSymbols) {
      return decisions.getOrDefault(asOf, new WeeklyDecision(asOf, null, List.of()));
    }

    @Override
    public Optional<IndicatorValues> weeklyIndicators(String symbol, LocalDate asOf) {
      return Optional.ofNullable(weeks.getOrDefault(symbol, Map.of()).get(asOf));
    }
  }
}
