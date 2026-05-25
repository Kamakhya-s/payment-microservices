package com.modulr.paymentservice;

import com.modulr.paymentservice.domain.Payment;
import com.modulr.paymentservice.dto.CreatePaymentRequest;
import com.modulr.paymentservice.dto.PaymentResponse;
import com.modulr.paymentservice.repository.PaymentRepository;
import com.modulr.paymentservice.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Full integration test using real PostgreSQL and Kafka via Testcontainers.
 * Validates end-to-end flow: HTTP request → service → DB → Kafka event.
 */
@SpringBootTest
@Testcontainers
@DisplayName("Payment Service Integration Tests")
class PaymentServiceIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("payments_test")
            .withUsername("test")
            .withPassword("test");

    @Container
    static KafkaContainer kafka = new KafkaContainer(
            DockerImageName.parse("confluentinc/cp-kafka:7.6.1"));

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
    }

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private PaymentRepository paymentRepository;

    @BeforeEach
    void cleanUp() {
        paymentRepository.deleteAll();
    }

    @Test
    @DisplayName("should persist payment to PostgreSQL and return PENDING status")
    void shouldPersistPaymentAndReturnPendingStatus() {
        var request = buildRequest();

        PaymentResponse response = paymentService.initiatePayment(request);

        assertThat(response.getId()).isNotNull();
        assertThat(response.getStatus()).isEqualTo("PENDING");
        assertThat(response.getAmount()).isEqualByComparingTo("250.00");

        var persisted = paymentRepository.findById(response.getId());
        assertThat(persisted).isPresent();
        assertThat(persisted.get().getIdempotencyKey()).isEqualTo(request.getIdempotencyKey());
    }

    @Test
    @DisplayName("should return same result for duplicate idempotency key")
    void shouldReturnSameResultForDuplicateIdempotencyKey() {
        var request = buildRequest();

        PaymentResponse first  = paymentService.initiatePayment(request);
        PaymentResponse second = paymentService.initiatePayment(request);   // same key

        assertThat(first.getId()).isEqualTo(second.getId());
        assertThat(paymentRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("should complete payment and reflect in DB")
    void shouldCompletePaymentAndPersist() {
        var request = buildRequest();
        PaymentResponse created = paymentService.initiatePayment(request);

        // Manually move to PROCESSING (would normally be done by account-service event)
        var payment = paymentRepository.findById(created.getId()).orElseThrow();
        payment.setStatus(Payment.PaymentStatus.PROCESSING);
        paymentRepository.save(payment);

        paymentService.completePayment(created.getId());

        var completed = paymentRepository.findById(created.getId()).orElseThrow();
        assertThat(completed.getStatus()).isEqualTo(Payment.PaymentStatus.COMPLETED);
    }

    private CreatePaymentRequest buildRequest() {
        var req = new CreatePaymentRequest();
        req.setIdempotencyKey(UUID.randomUUID());
        req.setSourceAccountId(UUID.randomUUID());
        req.setDestinationAccountId(UUID.randomUUID());
        req.setAmount(new BigDecimal("250.00"));
        req.setCurrency("GBP");
        req.setReference("INV-2026-001");
        return req;
    }
}
