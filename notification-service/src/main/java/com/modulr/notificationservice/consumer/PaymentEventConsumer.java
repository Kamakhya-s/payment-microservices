package com.modulr.notificationservice.consumer;

import com.modulr.common.events.PaymentInitiatedEvent;
import com.modulr.common.events.PaymentProcessedEvent;
import com.modulr.notificationservice.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.retrytopic.TopicSuffixingStrategy;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;

/**
 * Kafka consumer for payment domain events.
 *
 * Retry strategy:
 *   - 3 retries with exponential backoff (1s → 2s → 4s)
 *   - Unrecoverable failures route to dead-letter topic (payment.processed.DLT)
 *   - Each retry goes to a separate retry topic, preserving ordering on the main topic
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentEventConsumer {

    private final NotificationService notificationService;

    @RetryableTopic(
        attempts = "3",
        backoff = @Backoff(delay = 1000, multiplier = 2.0),
        topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE,
        dltTopicSuffix = ".DLT"
    )
    @KafkaListener(
        topics = "payment.initiated",
        groupId = "notification-service-group",
        containerFactory = "kafkaListenerContainerFactory"
    )
    public void onPaymentInitiated(PaymentInitiatedEvent event,
                                   @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
                                   @Header(KafkaHeaders.OFFSET) long offset) {
        log.info("Received PaymentInitiatedEvent: paymentId={}, topic={}, offset={}",
                event.getPaymentId(), topic, offset);

        notificationService.notifyPaymentInitiated(event);
    }

    @RetryableTopic(
        attempts = "3",
        backoff = @Backoff(delay = 1000, multiplier = 2.0),
        topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE
    )
    @KafkaListener(
        topics = "payment.processed",
        groupId = "notification-service-group",
        containerFactory = "kafkaListenerContainerFactory"
    )
    public void onPaymentProcessed(PaymentProcessedEvent event,
                                   @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
                                   @Header(KafkaHeaders.OFFSET) long offset) {
        log.info("Received PaymentProcessedEvent: paymentId={}, status={}, topic={}, offset={}",
                event.getPaymentId(), event.getStatus(), topic, offset);

        notificationService.notifyPaymentProcessed(event);
    }

    /**
     * Dead-letter handler — called after all retries are exhausted.
     * Logs and stores for manual review / alerting.
     */
    @DltHandler
    public void handleDlt(Object event,
                          @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
                          @Header(KafkaHeaders.EXCEPTION_MESSAGE) String errorMessage) {
        log.error("DLT message received: topic={}, error={}, payload={}", topic, errorMessage, event);
        // TODO: persist to dead_letter_events table for ops review
    }
}
