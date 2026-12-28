package com.equityseer.service.engine.cost;

import com.equityseer.config.engine.CostConfig;
import com.equityseer.modal.engine.CostBreakdown;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

/** NSE cash-delivery charges per order, and slippage-adjusted fill prices. */
@Service
public class TransactionCostModel {

  private static final int MONEY_SCALE = 4;

  public CostBreakdown buy(BigDecimal price, long quantity, CostConfig config) {
    return charges(price.multiply(BigDecimal.valueOf(quantity)), true, config);
  }

  public CostBreakdown sell(BigDecimal price, long quantity, CostConfig config) {
    return charges(price.multiply(BigDecimal.valueOf(quantity)), false, config);
  }

  public BigDecimal buyFillPrice(double price, CostConfig config) {
    return money(BigDecimal.valueOf(price).multiply(BigDecimal.ONE.add(config.getSlippagePct())));
  }

  public BigDecimal sellFillPrice(double price, CostConfig config) {
    return money(
        BigDecimal.valueOf(price).multiply(BigDecimal.ONE.subtract(config.getSlippagePct())));
  }

  private static CostBreakdown charges(BigDecimal value, boolean buy, CostConfig config) {
    BigDecimal brokerage =
        money(value.multiply(config.getBrokeragePct()).min(config.getBrokerageMaxPerOrder()));
    BigDecimal stt = money(value.multiply(config.getSttPct()));
    BigDecimal exchange = money(value.multiply(config.getExchangeChargePct()));
    BigDecimal sebi = money(value.multiply(config.getSebiFeePct()));
    BigDecimal stamp = buy ? money(value.multiply(config.getStampDutyBuyPct())) : BigDecimal.ZERO;
    BigDecimal gst = money(brokerage.add(exchange).add(sebi).multiply(config.getGstPct()));
    BigDecimal dp = buy ? BigDecimal.ZERO : config.getDpChargePerSell();
    BigDecimal total = brokerage.add(stt).add(exchange).add(sebi).add(stamp).add(gst).add(dp);
    return new CostBreakdown(value, brokerage, stt, exchange, sebi, stamp, gst, dp, total);
  }

  private static BigDecimal money(BigDecimal value) {
    return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
  }
}
