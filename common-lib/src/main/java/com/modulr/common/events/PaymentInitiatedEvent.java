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
 * Kafka event published when a payment is initiated.
 * Consumed by: notification-service, account-service (for balance reservation).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentInitiatedEvent {

    @JsonProperty("eventId")
    private UUID eventId;           // idempotency key — deduplicate on this

    @JsonProperty("correlationId")
    private UUID correlationId;     // trace across services

    @JsonProperty("paymentId")
    private UUID paymentId;

    @JsonProperty("sourceAccountId")
    private UUID sourceAccountId;

    @JsonProperty("destinationAccountId")
    private UUID destinationAccountId;

    @JsonProperty("amount")
    private BigDecimal amount;

    @JsonProperty("currency")
    private String currency;

    @JsonProperty("reference")
    private String reference;

    @JsonProperty("occurredAt")
    private Instant occurredAt;

    public static PaymentInitiatedEvent of(UUID paymentId, UUID sourceAccountId,
                                           UUID destinationAccountId, BigDecimal amount,
                                           String currency, String reference) {
        return PaymentInitiatedEvent.builder()
                .eventId(UUID.randomUUID())
                .correlationId(UUID.randomUUID())
                .paymentId(paymentId)
                .sourceAccountId(sourceAccountId)
                .destinationAccountId(destinationAccountId)
                .amount(amount)
                .currency(currency)
                .reference(reference)
                .occurredAt(Instant.now())
                .build();
    }
}
