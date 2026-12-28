package com.equityseer.service.strategy.mtf;

import java.time.LocalDate;
import java.util.List;

public interface UniverseProvider {
  List<String> symbols(LocalDate asOfDate);
}
