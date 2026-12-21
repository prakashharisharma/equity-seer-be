package com.equityseer.entity.trading;

import java.time.LocalDate;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ComparisonReport {

  private LocalDate startDate;
  private LocalDate endDate;
  private List<PerformanceMetrics> metrics;
}
