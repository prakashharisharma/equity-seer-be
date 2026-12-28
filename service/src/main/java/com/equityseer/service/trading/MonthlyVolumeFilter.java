package com.equityseer.service.trading;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.service.stock.StockOHLCVService;
import com.equityseer.service.technical.TechnicalAnalysisService;
import com.equityseer.type.TimeFrame;
import com.equityseer.util.CompletedCandleSelector;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Default liquidity filter for every strategy: monthly volume SMA 10 on the last completed month as
 * of the as-of date must be above 10 lakh.
 */
@Service
@RequiredArgsConstructor
public class MonthlyVolumeFilter {

  static final int SMA_PERIOD = 10;
  static final long MIN_VOLUME_SMA10 = 1_000_000L;
  private static final int FETCH_COUNT = 12;

  private final StockOHLCVService stockOHLCVService;
  private final TechnicalAnalysisService technicalAnalysisService;

  /** Volume SMA 10 of the last completed month, or null when that month is missing or short. */
  public Long volumeSma10(String symbol, LocalDate asOf) {
    LocalDate monthEnd = CompletedCandleSelector.completedMonthlyEnd(asOf);
    List<StockOHLCV> monthly =
        stockOHLCVService.get(symbol, TimeFrame.MONTHLY, FETCH_COUNT, monthEnd);
    if (!ready(monthly, monthEnd.withDayOfMonth(1))) {
      return null;
    }
    List<TechnicalIndicator<Long>> volumeSma =
        technicalAnalysisService.calculateVolumeSMA(symbol, monthly, SMA_PERIOD);
    if (volumeSma == null || volumeSma.isEmpty() || volumeSma.get(0).getValue() == null) {
      return null;
    }
    return volumeSma.get(0).getValue();
  }

  public boolean passes(String symbol, LocalDate asOf) {
    Long volumeSma = volumeSma10(symbol, asOf);
    return volumeSma != null && passed(volumeSma);
  }

  public static boolean passed(long volumeSma10) {
    return volumeSma10 > MIN_VOLUME_SMA10;
  }

  private static boolean ready(List<StockOHLCV> monthly, LocalDate monthStart) {
    if (monthly == null
        || monthly.size() < SMA_PERIOD
        || !monthStart.equals(monthly.get(0).getDate())) {
      return false;
    }
    StockOHLCV month = monthly.get(0);
    return month.getOpen() != null
        && month.getHigh() != null
        && month.getLow() != null
        && month.getClose() != null;
  }
}
