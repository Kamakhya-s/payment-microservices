package com.modulr.paymentservice.domain;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Core payment aggregate root.
 * Uses optimistic locking (@Version) to handle concurrent updates safely.
 */
@Entity
@Table(name = "payments", indexes = {
    @Index(name = "idx_payments_idempotency_key", columnList = "idempotency_key", unique = true),
    @Index(name = "idx_payments_source_account",  columnList = "source_account_id"),
    @Index(name = "idx_payments_status",           columnList = "status")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    /**
     * Client-supplied idempotency key. Duplicate submissions with the same key
     * return the original result without reprocessing.
     */
    @Column(name = "idempotency_key", nullable = false, unique = true, updatable = false)
    private UUID idempotencyKey;

    @Column(name = "source_account_id", nullable = false)
    private UUID sourceAccountId;

    @Column(name = "destination_account_id", nullable = false)
    private UUID destinationAccountId;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(length = 255)
    private String reference;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentStatus status;

    @Column(name = "failure_reason")
    private String failureReason;

    @Version
    @Column(nullable = false)
    private Long version;           // optimistic locking

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    // --- domain behaviour ---

    public void markCompleted() {
        if (this.status != PaymentStatus.PROCESSING) {
            throw new IllegalStateException("Cannot complete payment in status: " + this.status);
        }
        this.status = PaymentStatus.COMPLETED;
    }

    public void markFailed(String reason) {
        if (this.status == PaymentStatus.COMPLETED || this.status == PaymentStatus.REVERSED) {
            throw new IllegalStateException("Cannot fail payment in status: " + this.status);
        }
        this.status = PaymentStatus.FAILED;
        this.failureReason = reason;
    }

    public boolean isTerminal() {
        return status == PaymentStatus.COMPLETED
            || status == PaymentStatus.FAILED
            || status == PaymentStatus.REVERSED;
    }

    public enum PaymentStatus {
        PENDING, PROCESSING, COMPLETED, FAILED, REVERSED
    }
}
