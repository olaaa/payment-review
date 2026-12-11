package com.example.payments.application.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.example.payments.domain.model.NewPayment;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class RequestFingerprintTest {

    @Test
    void sameAmountWithDifferentScaleGivesSameFingerprint() {
        assertThat(RequestFingerprint.of(payment("100")))
                .isEqualTo(RequestFingerprint.of(payment("100.00")));
    }

    @Test
    void differentAmountGivesDifferentFingerprint() {
        assertThat(RequestFingerprint.of(payment("100.00")))
                .isNotEqualTo(RequestFingerprint.of(payment("150.00")));
    }

    @Test
    void fingerprintIsSha256Length() {
        assertThat(RequestFingerprint.of(payment("100.00"))).hasSize(32);
    }

    @Test
    void amountWithMoreThanTwoDecimalsIsNotRoundedSilently() {
        assertThatThrownBy(() -> RequestFingerprint.of(payment("100.005")))
                .isInstanceOf(ArithmeticException.class);
    }

    private static NewPayment payment(String amount) {
        return new NewPayment("acc-7", new BigDecimal(amount), "RUB", "tok_7Hq2mZ9xKp4c");
    }
}
