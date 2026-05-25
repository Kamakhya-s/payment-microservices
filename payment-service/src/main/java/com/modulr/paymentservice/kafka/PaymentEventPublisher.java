package com.modulr.paymentservice.kafka;

import com.modulr.common.events.PaymentInitiatedEvent;
import com.modulr.common.events.PaymentProcessedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Publishes domain events to Kafka topics.
 *
 * Uses async send with callbacks to avoid blocking the calling thread.
 * Failed publishes are logged — a separate outbox pattern or Kafka transaction
 * can be layered on top for exactly-once guarantees.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentEventPublisher {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${kafka.topics.payment-initiated:payment.initiated}")
    private String paymentInitiatedTopic;

    @Value("${kafka.topics.payment-processed:payment.processed}")
    private String paymentProcessedTopic;

    public void publishPaymentInitiated(PaymentInitiatedEvent event) {
        String key = event.getPaymentId().toString();  // ensures ordering per payment

        CompletableFuture<SendResult<String, Object>> future =
                kafkaTemplate.send(paymentInitiatedTopic, key, event);

        future.whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("Failed to publish PaymentInitiatedEvent: paymentId={}, error={}",
                        event.getPaymentId(), ex.getMessage(), ex);
                // TODO: persist to outbox table for guaranteed delivery
            } else {
                log.info("Published PaymentInitiatedEvent: paymentId={}, partition={}, offset={}",
                        event.getPaymentId(),
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset());
            }
        });
    }

    public void publishPaymentProcessed(UUID paymentId,
                                        PaymentProcessedEvent.PaymentStatus status,
                                        String failureReason) {
        var event = PaymentProcessedEvent.builder()
                .eventId(UUID.randomUUID())
                .correlationId(UUID.randomUUID())
                .paymentId(paymentId)
                .status(status)
                .failureReason(failureReason)
                .occurredAt(Instant.now())
                .build();

        CompletableFuture<SendResult<String, Object>> future =
                kafkaTemplate.send(paymentProcessedTopic, paymentId.toString(), event);

        future.whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("Failed to publish PaymentProcessedEvent: paymentId={}, error={}",
                        paymentId, ex.getMessage(), ex);
            } else {
                log.info("Published PaymentProcessedEvent: paymentId={}, status={}", paymentId, status);
            }
        });
    }
}
