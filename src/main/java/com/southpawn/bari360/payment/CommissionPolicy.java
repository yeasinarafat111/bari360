package com.southpawn.bari360.payment;

import com.southpawn.bari360.config.PaymentProperties;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Component;

/** What Bari360 keeps from a payment, by trade (percent comes from configuration). */
@Component
public class CommissionPolicy {

    public record Split(BigDecimal percent, BigDecimal commission, BigDecimal net) {}

    private final PaymentProperties props;

    public CommissionPolicy(PaymentProperties props) {
        this.props = props;
    }

    public Split split(BigDecimal amount, String trade) {
        BigDecimal percent = props.commissionPercent(trade);
        BigDecimal commission = amount.multiply(percent).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
        return new Split(percent, commission, amount.subtract(commission));
    }
}
