package com.modulr.common.exceptions;

import java.util.UUID;

/**
 * Thrown when a payment with the same idempotency key is submitted more than once.
 */
public class DuplicatePaymentException extends RuntimeException {
    private final UUID idempotencyKey;
    public DuplicatePaymentException(UUID idempotencyKey) {
        super("Duplicate payment request with idempotency key: " + idempotencyKey);
        this.idempotencyKey = idempotencyKey;
    }
    public UUID getIdempotencyKey() { return idempotencyKey; }
}
