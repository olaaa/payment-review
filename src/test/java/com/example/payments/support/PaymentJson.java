package com.example.payments.support;

/**
 * Тела запросов на платёж для тестов.
 */
public final class PaymentJson {

    private PaymentJson() {
    }

    public static String payment(String amount) {
        return payment("acc-7", amount, "RUB");
    }

    public static String payment(String accountId, String amount, String currency) {
        return """
                {
                  "accountId": "%s",
                  "amount": %s,
                  "currency": "%s",
                  "cardToken": "tok_7Hq2mZ9xKp4c"
                }
                """.formatted(accountId, amount, currency);
    }
}
