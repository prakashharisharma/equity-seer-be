package com.equityseer.service.engine.backtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.equityseer.config.engine.UniverseConfig;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class UniverseServiceTest {

  @Test
  void rebalancesStartAtTheQuarterContainingStart() {
    assertThat(
            UniverseService.rebalanceDates(
                LocalDate.of(2022, 2, 15), LocalDate.of(2022, 12, 31), 3))
        .containsExactly(
            LocalDate.of(2022, 1, 1),
            LocalDate.of(2022, 4, 1),
            LocalDate.of(2022, 7, 1),
            LocalDate.of(2022, 10, 1));
  }

  @Test
  void ranksOnDataStrictlyBeforeEachRebalance() {
    EngineMarketDataDao dao = mock(EngineMarketDataDao.class);
    when(dao.topByTurnover(LocalDate.of(2021, 7, 1), LocalDate.of(2022, 1, 1), 500, 100))
        .thenReturn(List.of("A", "B"));
    when(dao.topByTurnover(LocalDate.of(2021, 10, 1), LocalDate.of(2022, 4, 1), 500, 100))
        .thenReturn(List.of("B", "C"));

    UniverseSchedule schedule =
        new UniverseService(dao)
            .build(
                LocalDate.of(2022, 1, 1),
                LocalDate.of(2022, 4, 30),
                UniverseConfig.defaults(),
                100);

    verify(dao).topByTurnover(LocalDate.of(2021, 10, 1), LocalDate.of(2022, 4, 1), 500, 100);
    assertThat(schedule.membersAt(LocalDate.of(2022, 3, 31))).containsExactly("A", "B");
    assertThat(schedule.membersAt(LocalDate.of(2022, 4, 1))).containsExactly("B", "C");
    assertThat(schedule.allSymbols()).containsExactly("A", "B", "C");
  }

  @Test
  void noMembersBeforeFirstRebalance() {
    UniverseSchedule schedule =
        new UniverseSchedule(Map.of(LocalDate.of(2022, 1, 1), List.of("A")));

    assertThat(schedule.membersAt(LocalDate.of(2021, 12, 31))).isEmpty();
  }
}
