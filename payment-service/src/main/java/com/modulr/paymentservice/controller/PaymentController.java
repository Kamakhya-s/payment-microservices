package com.modulr.paymentservice.controller;

import com.modulr.paymentservice.dto.CreatePaymentRequest;
import com.modulr.paymentservice.dto.PaymentResponse;
import com.modulr.paymentservice.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * REST API for payment operations.
 *
 * POST /api/v1/payments          — initiate a payment (idempotent via Idempotency-Key header)
 * GET  /api/v1/payments/{id}     — retrieve payment by ID
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    /**
     * Initiate a new payment.
     *
     * The client MUST supply an Idempotency-Key header (UUID).
     * Re-submitting with the same key returns the original result — safe for retries.
     */
    @PostMapping
    public ResponseEntity<PaymentResponse> initiatePayment(
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody CreatePaymentRequest request) {

        request.setIdempotencyKey(idempotencyKey);
        log.info("Payment initiation request: sourceAccount={}, amount={} {}",
                request.getSourceAccountId(), request.getAmount(), request.getCurrency());

        PaymentResponse response = paymentService.initiatePayment(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{paymentId}")
    public ResponseEntity<PaymentResponse> getPayment(@PathVariable UUID paymentId) {
        return ResponseEntity.ok(paymentService.getPayment(paymentId));
    }
}
