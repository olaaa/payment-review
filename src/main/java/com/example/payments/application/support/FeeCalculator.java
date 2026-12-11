package com.example.payments.application.support;

import com.example.payments.config.PaymentProperties;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Component;

/**
 * Комиссия за платёж. Деньги — только {@link BigDecimal}: {@code double}
 * не хранит десятичные дроби точно.
 */
@Component
public class FeeCalculator {

    private static final int MONEY_SCALE = 2;

    private final PaymentProperties paymentProperties;

    public FeeCalculator(PaymentProperties paymentProperties) {
        this.paymentProperties = paymentProperties;
    }

    /**
     * Банковское округление HALF_EVEN: половина — к ближайшему чётному,
     * поэтому при массовых расчётах ошибки округления не копятся в одну сторону.
     */
    public BigDecimal feeFor(BigDecimal amount) {
        return amount.multiply(paymentProperties.feeRate())
                .setScale(MONEY_SCALE, RoundingMode.HALF_EVEN);
    }
}
