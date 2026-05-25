package com.modulr.common.events;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Kafka event published after payment processing completes (success or failure).
 * Consumed by: notification-service.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentProcessedEvent {

    @JsonProperty("eventId")
    private UUID eventId;

    @JsonProperty("correlationId")
    private UUID correlationId;

    @JsonProperty("paymentId")
    private UUID paymentId;

    @JsonProperty("status")
    private PaymentStatus status;

    @JsonProperty("amount")
    private BigDecimal amount;

    @JsonProperty("currency")
    private String currency;

    @JsonProperty("failureReason")
    private String failureReason;   // null on success

    @JsonProperty("occurredAt")
    private Instant occurredAt;

    public enum PaymentStatus {
        COMPLETED, FAILED, REVERSED
    }
}
