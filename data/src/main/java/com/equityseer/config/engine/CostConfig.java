package com.equityseer.config.engine;

import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * NSE cash-delivery charges and execution slippage. Rates are fractions of traded value. Capital
 * gains tax is not modelled.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class CostConfig {

  @Builder.Default private BigDecimal brokeragePct = new BigDecimal("0.0003");
  @Builder.Default private BigDecimal brokerageMaxPerOrder = new BigDecimal("20");

  /** Securities transaction tax on delivery trades, charged on both buy and sell. */
  @Builder.Default private BigDecimal sttPct = new BigDecimal("0.001");

  @Builder.Default private BigDecimal exchangeChargePct = new BigDecimal("0.0000297");

  /** SEBI turnover fee of Rs 10 per crore. */
  @Builder.Default private BigDecimal sebiFeePct = new BigDecimal("0.000001");

  @Builder.Default private BigDecimal stampDutyBuyPct = new BigDecimal("0.00015");

  /** GST on brokerage, exchange charges and SEBI fee. */
  @Builder.Default private BigDecimal gstPct = new BigDecimal("0.18");

  /** Depository charge per scrip per sell order, including GST. */
  @Builder.Default private BigDecimal dpChargePerSell = new BigDecimal("15.93");

  /** Adverse move applied to every fill: buys fill higher, sells lower. */
  @Builder.Default private BigDecimal slippagePct = new BigDecimal("0.001");

  public static CostConfig defaults() {
    return CostConfig.builder().build();
  }
}
