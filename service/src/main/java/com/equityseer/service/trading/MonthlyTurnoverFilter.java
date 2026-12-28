package com.equityseer.service.trading;

import com.equityseer.entity.stock.StockOHLCV;
import com.equityseer.modal.TechnicalIndicator;
import com.equityseer.service.technical.TechnicalAnalysisService;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MonthlyTurnoverFilter {

  static final int VOLUME_SMA_PERIOD = 10;
  static final long MIN_CLOSE_TIMES_VOLUME_SMA10 = 100_000_000L;

  private final TechnicalAnalysisService technicalAnalysisService;

  public boolean hasMinimumMonthlyTurnover(String symbol, List<StockOHLCV> monthlyCandles) {
    if (monthlyCandles == null || monthlyCandles.isEmpty()) {
      return false;
    }
    BigDecimal close = monthlyCandles.getFirst().getClose();
    if (close == null) {
      return false;
    }
    Long sma10 = volumeSma10(symbol, monthlyCandles);
    if (sma10 == null) {
      return false;
    }
    return close
            .multiply(BigDecimal.valueOf(sma10))
            .compareTo(BigDecimal.valueOf(MIN_CLOSE_TIMES_VOLUME_SMA10))
        >= 0;
  }

  Long volumeSma10(String symbol, List<StockOHLCV> monthlyCandles) {
    if (monthlyCandles == null || monthlyCandles.size() < VOLUME_SMA_PERIOD) {
      return null;
    }
    List<TechnicalIndicator<Long>> volumeSma =
        technicalAnalysisService.calculateVolumeSMA(symbol, monthlyCandles, VOLUME_SMA_PERIOD);
    if (volumeSma == null || volumeSma.isEmpty() || volumeSma.getFirst().getValue() == null) {
      return null;
    }
    return volumeSma.getFirst().getValue();
  }
}
