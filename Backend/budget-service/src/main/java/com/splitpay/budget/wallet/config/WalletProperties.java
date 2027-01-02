package com.splitpay.budget.wallet.config;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "wallet")
public record WalletProperties(String currency, TopUp topUp) {

    public record TopUp(BigDecimal maxVerified, BigDecimal maxUnverified) {
    }
}
