package com.equityseer.service.strategy.mtf;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class TransactionCostModel {
  @Builder.Default private final double brokerageRate = 0.0003;
  @Builder.Default private final double sttRate = 0.001;
  @Builder.Default private final double exchangeRate = 0.0000325;
  @Builder.Default private final double gstOnBrokerageAndExchange = 0.18;
  @Builder.Default private final double stampDutyRate = 0.00015;
  @Builder.Default private final double slippageRate = 0.0005;

  public double roundTripCost(double notional) {
    double brokerage = notional * brokerageRate * 2;
    double stt = notional * sttRate;
    double exchange = notional * exchangeRate * 2;
    double gst = (brokerage + exchange) * gstOnBrokerageAndExchange;
    double stamp = notional * stampDutyRate;
    double slippage = notional * slippageRate * 2;
    return brokerage + stt + exchange + gst + stamp + slippage;
  }
}
