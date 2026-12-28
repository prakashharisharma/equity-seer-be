package com.equityseer.service.engine.backtest;

import com.equityseer.config.engine.UniverseConfig;
import com.equityseer.util.CandleAggregator;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Builds the point-in-time universe: on the first day of every rebalance period, the top symbols by
 * traded value over the preceding ranking window (data strictly before the rebalance date).
 * Delisted symbols missing from the database cannot be included, so survivorship bias remains.
 */
@Service
@RequiredArgsConstructor
public class UniverseService {

  private final EngineMarketDataDao engineMarketDataDao;

  public UniverseSchedule build(
      LocalDate start, LocalDate end, UniverseConfig config, int minRankingSessions) {
    Map<LocalDate, List<String>> members = new LinkedHashMap<>();
    for (LocalDate rebalance : rebalanceDates(start, end, config.getRebalanceEveryMonths())) {
      members.put(
          rebalance,
          engineMarketDataDao.topByTurnover(
              rebalance.minusMonths(config.getTurnoverRankingLookbackMonths()),
              rebalance,
              config.getUniverseSize(),
              minRankingSessions));
    }
    return new UniverseSchedule(members);
  }

  /** Quarter starts (or every {@code stepMonths} from the quarter containing start) up to end. */
  static List<LocalDate> rebalanceDates(LocalDate start, LocalDate end, int stepMonths) {
    List<LocalDate> dates = new ArrayList<>();
    int step = Math.max(1, stepMonths);
    for (LocalDate date = CandleAggregator.quarterStart(start);
        !date.isAfter(end);
        date = date.plusMonths(step)) {
      dates.add(date);
    }
    return dates;
  }
}
