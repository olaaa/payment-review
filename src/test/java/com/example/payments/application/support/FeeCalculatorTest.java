package com.example.payments.application.support;

import static org.assertj.core.api.Assertions.assertThat;
import com.example.payments.config.PaymentProperties;
import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FeeCalculatorTest {

    private final FeeCalculator feeCalculator =
            new FeeCalculator(new PaymentProperties(new BigDecimal("0.015")));

    /* Банковское округление HALF_EVEN: ровно половина — к чётной цифре.
       1.00 * 0.015 = 0.015 -> 0.02 (1 нечётная, вверх к 2)
       3.00 * 0.015 = 0.045 -> 0.04 (4 чётная, остаётся; HALF_UP дал бы 0.05) */
    @ParameterizedTest
    @CsvSource({
            "100.00, 1.50",
            "10.30, 0.15",
            "10.50, 0.16",
            "1.00, 0.02",
            "3.00, 0.04"
    })
    void feeIsRoundedHalfEven(String amount, String expectedFee) {
        assertThat(feeCalculator.feeFor(new BigDecimal(amount)))
                .isEqualByComparingTo(expectedFee);
    }
}
