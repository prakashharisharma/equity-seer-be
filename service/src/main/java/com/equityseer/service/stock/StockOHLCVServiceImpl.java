package com.equityseer.service.stock;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.repository.stock.StockOHLCVRepository;
import com.equityseer.service.engine.series.CorporateActionAdjuster;
import com.equityseer.type.TimeFrame;
import com.equityseer.util.CandleAggregator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class StockOHLCVServiceImpl implements StockOHLCVService {
  private static final int MAX_AGGREGATED_PERIODS = 700;
  private static final double CORPORATE_ACTION_MAX_DROP_RATIO = 0.60;
  private static final double CORPORATE_ACTION_MIN_RISE_RATIO = 1.80;

  private final StockOHLCVRepository repository;

  public StockOHLCVServiceImpl(StockOHLCVRepository repository) {
    this.repository = repository;
  }

  @Override
  public StockOHLCV save(StockOHLCV ohlcv) {
    validate(ohlcv);
    log.debug("Saving OHLCV symbol={} date={}", ohlcv.getSymbol(), ohlcv.getDate());
    return repository.save(ohlcv);
  }

  @Override
  @Transactional
  public List<StockOHLCV> saveAll(List<StockOHLCV> ohlcvs) {
    Objects.requireNonNull(ohlcvs, "ohlcvs must not be null");
    for (StockOHLCV ohlcv : ohlcvs) {
      validate(ohlcv);
    }
    log.info("Saving {} OHLCV rows", ohlcvs.size());
    return repository.saveAll(ohlcvs);
  }

  @Override
  public List<StockOHLCV> findBySymbolAndDateRange(String symbol, LocalDate start, LocalDate end) {
    requireNonBlank(symbol, "symbol must not be blank");
    Objects.requireNonNull(start, "start must not be null");
    Objects.requireNonNull(end, "end must not be null");
    if (end.isBefore(start)) {
      throw new IllegalArgumentException("end must be >= start");
    }
    return repository.findBySymbolAndDateBetween(symbol, start, end);
  }

  @Override
  public Optional<StockOHLCV> findBySymbolAndDate(String symbol, LocalDate date) {
    requireNonBlank(symbol, "symbol must not be blank");
    Objects.requireNonNull(date, "date must not be null");
    return repository.findBySymbolAndDate(symbol, date);
  }

  @Override
  public Optional<StockOHLCV> findLatestBySymbol(String symbol) {
    requireNonBlank(symbol, "symbol must not be blank");
    return Optional.ofNullable(repository.findFirstBySymbolOrderByDateDesc(symbol));
  }

  @Override
  @Transactional
  public StockOHLCV upsert(StockOHLCV ohlcv) {
    validate(ohlcv);
    String symbol = ohlcv.getSymbol();
    LocalDate date = ohlcv.getDate();

    Optional<StockOHLCV> existingOpt = repository.findBySymbolAndDate(symbol, date);
    if (existingOpt.isPresent()) {
      StockOHLCV existing = existingOpt.get();
      existing.setOpen(ohlcv.getOpen());
      existing.setHigh(ohlcv.getHigh());
      existing.setLow(ohlcv.getLow());
      existing.setClose(ohlcv.getClose());
      existing.setVolume(ohlcv.getVolume());
      log.info("Updated OHLCV symbol={} date={}", symbol, date);
      return repository.save(existing);
    }

    log.info("Inserted OHLCV symbol={} date={}", symbol, date);
    return repository.save(ohlcv);
  }

  private static void validate(StockOHLCV ohlcv) {
    Objects.requireNonNull(ohlcv, "ohlcv must not be null");

    Objects.requireNonNull(ohlcv.getDate(), "date must not be null");
    requireNonBlank(ohlcv.getSymbol(), "symbol must not be blank");

    requireNonNullDecimal(ohlcv.getOpen(), "open must not be null");
    BigDecimal high = requireNonNullDecimal(ohlcv.getHigh(), "high must not be null");
    BigDecimal low = requireNonNullDecimal(ohlcv.getLow(), "low must not be null");
    requireNonNullDecimal(ohlcv.getClose(), "close must not be null");

    Long volume = Objects.requireNonNull(ohlcv.getVolume(), "volume must not be null");
    if (volume <= 0) {
      throw new IllegalArgumentException("volume must be positive");
    }

    if (high.compareTo(low) < 0) {
      throw new IllegalArgumentException("high must be >= low");
    }
  }

  private static BigDecimal requireNonNullDecimal(BigDecimal value, String message) {
    return Objects.requireNonNull(value, message);
  }

  private static void requireNonBlank(String value, String message) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(message);
    }
  }

  @Override
  public List<StockOHLCV> get(String symbol, TimeFrame timeframe, int countBack) {
    return get(symbol, timeframe, countBack, LocalDate.now());
  }

  @Override
  public List<StockOHLCV> get(
      String symbol, TimeFrame timeframe, int countBack, LocalDate upToDate) {
    requireNonBlank(symbol, "symbol must not be blank");
    Objects.requireNonNull(upToDate, "upToDate must not be null");

    if (countBack <= 0) {
      countBack = 700; // Default count
    }

    log.debug(
        "Getting {} OHLCV data for symbol: {}, countBack: {}, upToDate: {}",
        timeframe,
        symbol,
        countBack,
        upToDate);

    switch (timeframe) {
      case DAILY:
        return repository.findBySymbolAndDateLessThanEqualOrderByDateDesc(symbol, upToDate).stream()
            .limit(countBack)
            .toList();
      case WEEKLY:
        return getWeeklyData(symbol, countBack, upToDate);
      case MONTHLY:
        return getMonthlyData(symbol, countBack, upToDate);
      case QUARTERLY:
        return getQuarterlyData(symbol, countBack, upToDate);
      case YEARLY:
        return getYearlyData(symbol, countBack, upToDate);
      default:
        throw new IllegalArgumentException("Unsupported timeframe: " + timeframe);
    }
  }

  @Override
  public List<StockOHLCV> getAdjusted(
      String symbol, TimeFrame timeframe, int countBack, LocalDate upToDate) {
    requireNonBlank(symbol, "symbol must not be blank");
    Objects.requireNonNull(upToDate, "upToDate must not be null");
    int count = countBack <= 0 ? 700 : countBack;
    List<StockOHLCV> daily =
        new ArrayList<>(
            timeframe == TimeFrame.DAILY
                ? get(symbol, TimeFrame.DAILY, count, upToDate)
                : repository.findBySymbolAndDateBetween(
                    symbol, rangeStart(timeframe, count, upToDate), upToDate));
    daily.sort(Comparator.comparing(StockOHLCV::getDate));
    List<StockOHLCV> adjusted =
        CorporateActionAdjuster.backAdjust(
            daily, CORPORATE_ACTION_MAX_DROP_RATIO, CORPORATE_ACTION_MIN_RISE_RATIO);
    if (adjusted != daily) {
      log.debug("{} {} candles back-adjusted for suspected corporate actions", symbol, timeframe);
    }
    if (timeframe == TimeFrame.DAILY) {
      return adjusted.reversed();
    }
    return aggregateCapped(adjusted, timeframe);
  }

  private static LocalDate rangeStart(TimeFrame timeframe, int countBack, LocalDate upToDate) {
    return switch (timeframe) {
      case DAILY -> upToDate;
      case WEEKLY -> upToDate.minusWeeks(countBack);
      case MONTHLY -> upToDate.minusMonths(countBack);
      case QUARTERLY -> upToDate.minusMonths(countBack * 3L);
      case YEARLY -> upToDate.minusYears(countBack);
    };
  }

  @Override
  public List<StockOHLCV> aggregate(List<StockOHLCV> dailyData, TimeFrame timeframe) {
    if (dailyData == null || dailyData.isEmpty() || timeframe == null) {
      return List.of();
    }
    return switch (timeframe) {
      case DAILY -> dailyData;
      case WEEKLY -> aggregateWeeklyData(dailyData);
      case MONTHLY -> aggregateMonthlyData(dailyData);
      case QUARTERLY -> aggregateQuarterlyData(dailyData);
      case YEARLY -> aggregateYearlyData(dailyData);
    };
  }

  private List<StockOHLCV> getWeeklyData(String symbol, int countBack, LocalDate upToDate) {
    LocalDate startDate = upToDate.minusWeeks(countBack);

    List<StockOHLCV> dailyData = repository.findBySymbolAndDateBetween(symbol, startDate, upToDate);

    return aggregateWeeklyData(dailyData);
  }

  private List<StockOHLCV> getMonthlyData(String symbol, int countBack, LocalDate upToDate) {
    LocalDate startDate = upToDate.minusMonths(countBack);

    List<StockOHLCV> dailyData = repository.findBySymbolAndDateBetween(symbol, startDate, upToDate);

    return aggregateMonthlyData(dailyData);
  }

  private List<StockOHLCV> getQuarterlyData(String symbol, int countBack, LocalDate upToDate) {
    LocalDate startDate = upToDate.minusMonths(countBack * 3L);
    List<StockOHLCV> dailyData = repository.findBySymbolAndDateBetween(symbol, startDate, upToDate);
    return aggregateQuarterlyData(dailyData);
  }

  private List<StockOHLCV> getYearlyData(String symbol, int countBack, LocalDate upToDate) {
    LocalDate startDate = upToDate.minusYears(countBack);

    List<StockOHLCV> dailyData = repository.findBySymbolAndDateBetween(symbol, startDate, upToDate);

    return aggregateYearlyData(dailyData);
  }

  private List<StockOHLCV> aggregateWeeklyData(List<StockOHLCV> dailyData) {
    return aggregateCapped(dailyData, TimeFrame.WEEKLY);
  }

  private List<StockOHLCV> aggregateMonthlyData(List<StockOHLCV> dailyData) {
    return aggregateCapped(dailyData, TimeFrame.MONTHLY);
  }

  private List<StockOHLCV> aggregateQuarterlyData(List<StockOHLCV> dailyData) {
    return aggregateCapped(dailyData, TimeFrame.QUARTERLY);
  }

  private List<StockOHLCV> aggregateYearlyData(List<StockOHLCV> dailyData) {
    return aggregateCapped(dailyData, TimeFrame.YEARLY);
  }

  private static List<StockOHLCV> aggregateCapped(List<StockOHLCV> dailyData, TimeFrame timeFrame) {
    return CandleAggregator.aggregate(dailyData, timeFrame).stream()
        .limit(MAX_AGGREGATED_PERIODS)
        .toList();
  }

  static LocalDate quarterStart(LocalDate date) {
    return CandleAggregator.quarterStart(date);
  }
}
