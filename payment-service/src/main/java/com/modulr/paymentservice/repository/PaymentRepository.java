package com.modulr.paymentservice.repository;

import com.modulr.paymentservice.domain.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    /**
     * Idempotency check — look up existing payment by client-supplied key.
     */
    Optional<Payment> findByIdempotencyKey(UUID idempotencyKey);

    /**
     * Lock a payment row for processing update (avoids lost updates under concurrency).
     */
    @Query("SELECT p FROM Payment p WHERE p.id = :id")
    Optional<Payment> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByIdempotencyKey(UUID idempotencyKey);
}
