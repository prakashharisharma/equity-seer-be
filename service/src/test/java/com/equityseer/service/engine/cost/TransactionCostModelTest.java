package com.equityseer.service.engine.cost;

import static org.assertj.core.api.Assertions.assertThat;

import com.equityseer.config.engine.CostConfig;
import com.equityseer.modal.engine.CostBreakdown;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class TransactionCostModelTest {

  private final TransactionCostModel model = new TransactionCostModel();
  private final CostConfig config = CostConfig.defaults();

  @Test
  void buyOfOneLakhIncludesSttStampAndGst() {
    CostBreakdown buy = model.buy(new BigDecimal("100"), 1000, config);

    assertThat(buy.brokerage()).isEqualByComparingTo("20");
    assertThat(buy.stt()).isEqualByComparingTo("100");
    assertThat(buy.exchangeCharges()).isEqualByComparingTo("2.97");
    assertThat(buy.sebiFee()).isEqualByComparingTo("0.10");
    assertThat(buy.stampDuty()).isEqualByComparingTo("15");
    assertThat(buy.gst()).isEqualByComparingTo("4.1526");
    assertThat(buy.dpCharges()).isEqualByComparingTo("0");
    assertThat(buy.total()).isEqualByComparingTo("142.2226");
  }

  @Test
  void sellPaysSttAndDpButNoStampDuty() {
    CostBreakdown sell = model.sell(new BigDecimal("100"), 1000, config);

    assertThat(sell.stampDuty()).isEqualByComparingTo("0");
    assertThat(sell.dpCharges()).isEqualByComparingTo("15.93");
    assertThat(sell.total()).isEqualByComparingTo("143.1526");
  }

  @Test
  void smallOrderBrokerageIsPercentageBelowCap() {
    assertThat(model.buy(new BigDecimal("100"), 100, config).brokerage()).isEqualByComparingTo("3");
  }

  @Test
  void slippageMovesFillsAgainstTheTrader() {
    assertThat(model.buyFillPrice(100, config)).isEqualByComparingTo("100.1");
    assertThat(model.sellFillPrice(100, config)).isEqualByComparingTo("99.9");
  }
}
