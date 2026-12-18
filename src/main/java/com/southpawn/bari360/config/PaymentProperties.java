package com.southpawn.bari360.config;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Where customers send money (Bari360's own account) and what Bari360 keeps per trade.
 * Account details are shown to customers on the job page; they are not secrets, but they come from the environment.
 */
@ConfigurationProperties(prefix = "bari360.pay")
public record PaymentProperties(String bankName, String bankAccountName, String bankAccountNumber, String bankBranch,
                                String bkash, BigDecimal defaultCommission, Map<String, BigDecimal> commission) {

    /** Commission percent for a trade (case-insensitive), or the default. */
    public BigDecimal commissionPercent(String trade) {
        if (trade != null && commission != null) {
            BigDecimal p = commission.get(trade.trim().toLowerCase(Locale.ROOT));
            if (p != null) return p;
        }
        return defaultCommission != null ? defaultCommission : new BigDecimal("10");
    }

    public boolean bankConfigured() {
        return !blank(bankAccountNumber);
    }

    public boolean bkashConfigured() {
        return !blank(bkash);
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
