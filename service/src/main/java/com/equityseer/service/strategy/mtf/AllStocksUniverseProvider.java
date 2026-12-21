package com.equityseer.service.strategy.mtf;

import com.equityseer.entity.stock.Stock;
import com.equityseer.service.StockService;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component("mtfAllStocksUniverseProvider")
@RequiredArgsConstructor
public class AllStocksUniverseProvider implements UniverseProvider {

  private final StockService stockService;

  @Override
  public List<String> symbols(LocalDate asOfDate) {
    return stockService.list().stream().map(Stock::getSymbol).toList();
  }
}
