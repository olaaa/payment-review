package com.example.payments.api;

import com.example.payments.api.dto.PaymentRequest;
import com.example.payments.api.dto.PaymentResponse;
import com.example.payments.api.error.PaymentRejectedException;
import com.example.payments.application.service.PaymentService;
import com.example.payments.domain.model.Payment;
import com.example.payments.domain.model.PaymentResult;
import com.example.payments.domain.value.PaymentStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Контроллер только принимает запрос и отдаёт ответ: логика — в {@link PaymentService},
 * ошибки — в {@link ApiExceptionHandler}.
 */
@RestController
@RequestMapping("/payments")
public class PaymentController {

    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    public static final String REPLAYED_HEADER = "Idempotent-Replayed";

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    public ResponseEntity<PaymentResponse> createPayment(
            @RequestHeader(IDEMPOTENCY_KEY_HEADER) @NotBlank @Size(max = 255) String idempotencyKey,
            @Valid @RequestBody PaymentRequest paymentRequest) {
        PaymentResult paymentResult =
                paymentService.pay(idempotencyKey, paymentRequest.toNewPayment());
        Payment payment = paymentResult.payment();
        if (payment.status() == PaymentStatus.REJECTED) {
            throw new PaymentRejectedException(payment.id(), paymentResult.replayed());
        }
        /* 201 Created и адрес нового ресурса; повтор — тот же ответ с пометкой */
        return ResponseEntity.created(URI.create("/payments/" + payment.id()))
                .header(REPLAYED_HEADER, String.valueOf(paymentResult.replayed()))
                .body(PaymentResponse.from(payment));
    }

    /* Статус платежа — из базы, а не из static HashMap */
    @GetMapping("/{paymentId}")
    public PaymentResponse getPayment(@PathVariable UUID paymentId) {
        return PaymentResponse.from(paymentService.findPayment(paymentId));
    }
}
