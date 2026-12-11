package com.example.payments.api;

import static com.example.payments.support.PaymentJson.payment;
import static org.assertj.core.api.Assertions.assertThat;
import com.example.payments.support.AbstractIntegrationTest;
import com.example.payments.support.PaymentJson;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class PaymentApiTest extends AbstractIntegrationTest {

    @Test
    void createsPaymentWithFeeAndLocation() throws Exception {
        antifraud.approve();

        MvcTestResult result = postPayment("key-1", payment("100.00"));

        assertThat(result).hasStatus(HttpStatus.CREATED)
                .hasHeader("Idempotent-Replayed", "false");
        String paymentId = paymentIdOf(result);
        assertThat(result.getResponse().getHeader("Location"))
                .isEqualTo("/payments/" + paymentId);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("COMPLETED");
        assertThat(result).bodyJson().extractingPath("$.fee").isEqualTo(1.50);
        assertThat(result).bodyJson().extractingPath("$.total").isEqualTo(101.50);
        assertThat(outboxEventsFor(paymentId)).isEqualTo(1);
    }

    @Test
    void replayWithSameKeyAndSameDataReturnsSavedPayment() throws Exception {
        antifraud.approve();
        MvcTestResult first = postPayment("key-2", payment("100"));

        /* 100.00 вместо 100 — та же операция, отпечаток совпадает */
        MvcTestResult second = postPayment("key-2", payment("100.00"));

        assertThat(second).hasStatus(HttpStatus.CREATED)
                .hasHeader("Idempotent-Replayed", "true");
        assertThat(paymentIdOf(second)).isEqualTo(paymentIdOf(first));
        assertThat(antifraud.checkCallCount()).isEqualTo(1);
        assertThat(paymentCount()).isEqualTo(1);
    }

    @Test
    void sameKeyWithOtherDataIsRejectedWith422() {
        antifraud.approve();
        postPayment("key-3", payment("100.00"));

        MvcTestResult second = postPayment("key-3", payment("150.00"));

        assertThat(second).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(second).bodyJson().extractingPath("$.title").isEqualTo("Idempotency key reused");
        assertThat(paymentCount()).isEqualTo(1);
    }

    @Test
    void rejectedPaymentIsSavedAndReplayedWithoutSecondCheck() {
        antifraud.reject();

        MvcTestResult first = postPayment("key-4", payment("100.00"));
        MvcTestResult second = postPayment("key-4", payment("100.00"));

        assertThat(first).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT)
                .hasHeader("Idempotent-Replayed", "false");
        assertThat(first).bodyJson().extractingPath("$.title").isEqualTo("Payment rejected");
        assertThat(second).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT)
                .hasHeader("Idempotent-Replayed", "true");
        assertThat(antifraud.checkCallCount()).isEqualTo(1);
        assertThat(statusOfOnlyPayment()).isEqualTo("REJECTED");
        assertThat(outboxEventCount()).isZero();
    }

    @Test
    void antifraudServerErrorsAreRetriedThenKeyIsReleased() {
        antifraud.failWithServerError();

        MvcTestResult failed = postPayment("key-5", payment("100.00"));

        assertThat(failed).hasStatus(HttpStatus.SERVICE_UNAVAILABLE)
                .hasHeader("Retry-After", "10");
        /* max-attempts: 3 — первая попытка и два повтора */
        assertThat(antifraud.checkCallCount()).isEqualTo(3);
        assertThat(paymentCount()).isZero();

        antifraud.reset();
        antifraud.approve();
        MvcTestResult retried = postPayment("key-5", payment("100.00"));

        assertThat(retried).hasStatus(HttpStatus.CREATED)
                .hasHeader("Idempotent-Replayed", "false");
    }

    @Test
    void slowAntifraudHitsReadTimeout() {
        /* read-timeout в тестах 500 мс */
        antifraud.approveAfter(1500);

        MvcTestResult result = postPayment("key-6", payment("100.00"));

        assertThat(result).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(paymentCount()).isZero();
    }

    @Test
    void emptyAntifraudAnswerIsFailureNotNullPointerException() {
        antifraud.respondWithEmptyBody();

        MvcTestResult result = postPayment("key-7", payment("100.00"));

        assertThat(result).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void openCircuitBreakerStopsCallingAntifraud() {
        antifraud.failWithServerError();
        /* Два платежа по три попытки — шесть неудач: больше
           minimum-number-of-calls (5), доля неудач 100% */
        postPayment("key-8a", payment("100.00"));
        postPayment("key-8b", payment("100.00"));
        int callsBeforeOpen = antifraud.checkCallCount();

        MvcTestResult result = postPayment("key-8c", payment("100.00"));

        assertThat(result).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(antifraud.checkCallCount()).isEqualTo(callsBeforeOpen);
    }

    @Test
    void repeatWhileFirstRequestIsInProgressGets409() throws Exception {
        antifraud.approveAfter(400);
        CompletableFuture<MvcTestResult> first = CompletableFuture.supplyAsync(
                () -> postPayment("key-9", payment("100.00")));
        Thread.sleep(150);

        MvcTestResult second = postPayment("key-9", payment("100.00"));

        assertThat(second).hasStatus(HttpStatus.CONFLICT)
                .hasHeader("Retry-After", "1");
        assertThat(first.get()).hasStatus(HttpStatus.CREATED);
    }

    @Test
    void invalidRequestsGet400WithoutCallingAntifraud() {
        antifraud.approve();

        assertThat(postPayment("key-10", payment("-1"))).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(postPayment("key-11", payment("1.005"))).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(postPayment("key-12", payment("acc-7", "1.00", "rub"))).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(mockMvc.post().uri("/payments")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payment("1.00")))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(antifraud.checkCallCount()).isZero();
    }

    @Test
    void getsPaymentStatusFromDatabase() throws Exception {
        antifraud.approve();
        String paymentId = paymentIdOf(postPayment("key-13", payment("100.00")));

        assertThat(mockMvc.get().uri("/payments/{paymentId}", paymentId))
                .hasStatusOk()
                .bodyJson().extractingPath("$.status").isEqualTo("COMPLETED");
        assertThat(mockMvc.get().uri("/payments/{paymentId}", UUID.randomUUID()))
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    private MvcTestResult postPayment(String idempotencyKey, String body) {
        return mockMvc.post().uri("/payments")
                .header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }

    private static String paymentIdOf(MvcTestResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.paymentId");
    }

    private long paymentCount() {
        return jdbcClient.sql("SELECT count(*) FROM payments").query(Long.class).single();
    }

    private String statusOfOnlyPayment() {
        return jdbcClient.sql("SELECT status FROM payments").query(String.class).single();
    }

    private long outboxEventCount() {
        return jdbcClient.sql("SELECT count(*) FROM outbox").query(Long.class).single();
    }

    private long outboxEventsFor(String paymentId) {
        return jdbcClient.sql("""
                        SELECT count(*)
                        FROM outbox
                        WHERE aggregate_id = :paymentId
                        """)
                .param("paymentId", UUID.fromString(paymentId))
                .query(Long.class)
                .single();
    }
}
