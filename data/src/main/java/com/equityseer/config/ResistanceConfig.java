package com.equityseer.config;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResistanceConfig {

  @Builder.Default private int lookbackPeriod = 36;
  @Builder.Default private double priceTolerance = 1.0;
}
