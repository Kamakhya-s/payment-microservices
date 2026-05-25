package com.modulr.paymentservice.service;

import com.modulr.common.events.PaymentInitiatedEvent;
import com.modulr.common.events.PaymentProcessedEvent;
import com.modulr.common.exceptions.DuplicatePaymentException;
import com.modulr.paymentservice.domain.Payment;
import com.modulr.paymentservice.domain.Payment.PaymentStatus;
import com.modulr.paymentservice.dto.CreatePaymentRequest;
import com.modulr.paymentservice.dto.PaymentResponse;
import com.modulr.paymentservice.kafka.PaymentEventPublisher;
import com.modulr.paymentservice.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentEventPublisher eventPublisher;
    private final PaymentMapper paymentMapper;

    /**
     * Initiates a payment with idempotency guarantee.
     *
     * If a payment with the same idempotency key already exists, returns the
     * existing result without creating a duplicate — safe for client retries.
     *
     * @param request the payment request from the API layer
     * @return response with payment details and current status
     */
    @Transactional
    public PaymentResponse initiatePayment(CreatePaymentRequest request) {
        // --- Idempotency check ---
        var existing = paymentRepository.findByIdempotencyKey(request.getIdempotencyKey());
        if (existing.isPresent()) {
            log.info("Idempotent hit: paymentId={}, idempotencyKey={}",
                    existing.get().getId(), request.getIdempotencyKey());
            return paymentMapper.toResponse(existing.get());
        }

        // --- Persist new payment ---
        var payment = Payment.builder()
                .idempotencyKey(request.getIdempotencyKey())
                .sourceAccountId(request.getSourceAccountId())
                .destinationAccountId(request.getDestinationAccountId())
                .amount(request.getAmount())
                .currency(request.getCurrency())
                .reference(request.getReference())
                .status(PaymentStatus.PENDING)
                .build();

        payment = paymentRepository.save(payment);
        log.info("Payment created: id={}, amount={} {}", payment.getId(), payment.getAmount(), payment.getCurrency());

        // --- Publish domain event to Kafka ---
        // Event is published AFTER the DB commit to ensure consistency:
        // if Kafka publish fails, the payment remains PENDING and can be retried.
        var event = PaymentInitiatedEvent.of(
                payment.getId(),
                payment.getSourceAccountId(),
                payment.getDestinationAccountId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getReference()
        );

        eventPublisher.publishPaymentInitiated(event);

        return paymentMapper.toResponse(payment);
    }

    /**
     * Marks a payment as completed after downstream processing confirms success.
     * Called by the Kafka consumer when account-service confirms the debit.
     */
    @Transactional
    public void completePayment(UUID paymentId) {
        var payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new IllegalArgumentException("Payment not found: " + paymentId));

        if (payment.isTerminal()) {
            log.warn("Skipping complete — payment already in terminal state: id={}, status={}",
                    paymentId, payment.getStatus());
            return;
        }

        payment.markCompleted();
        paymentRepository.save(payment);
        log.info("Payment completed: id={}", paymentId);

        eventPublisher.publishPaymentProcessed(paymentId,
                PaymentProcessedEvent.PaymentStatus.COMPLETED, null);
    }

    /**
     * Marks a payment as failed. Idempotent — no-op if already terminal.
     */
    @Transactional
    public void failPayment(UUID paymentId, String reason) {
        var payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new IllegalArgumentException("Payment not found: " + paymentId));

        if (payment.isTerminal()) {
            log.warn("Skipping fail — payment already in terminal state: id={}, status={}",
                    paymentId, payment.getStatus());
            return;
        }

        payment.markFailed(reason);
        paymentRepository.save(payment);
        log.warn("Payment failed: id={}, reason={}", paymentId, reason);

        eventPublisher.publishPaymentProcessed(paymentId,
                PaymentProcessedEvent.PaymentStatus.FAILED, reason);
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPayment(UUID paymentId) {
        return paymentRepository.findById(paymentId)
                .map(paymentMapper::toResponse)
                .orElseThrow(() -> new IllegalArgumentException("Payment not found: " + paymentId));
    }
}
