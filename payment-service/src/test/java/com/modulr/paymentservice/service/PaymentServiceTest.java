package com.modulr.paymentservice.service;

import com.modulr.paymentservice.domain.Payment;
import com.modulr.paymentservice.dto.CreatePaymentRequest;
import com.modulr.paymentservice.dto.PaymentResponse;
import com.modulr.paymentservice.kafka.PaymentEventPublisher;
import com.modulr.paymentservice.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("PaymentService")
class PaymentServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private PaymentEventPublisher eventPublisher;

    @Mock
    private PaymentMapper paymentMapper;

    @InjectMocks
    private PaymentService paymentService;

    private CreatePaymentRequest validRequest;
    private UUID idempotencyKey;

    @BeforeEach
    void setUp() {
        idempotencyKey = UUID.randomUUID();
        validRequest = new CreatePaymentRequest();
        validRequest.setIdempotencyKey(idempotencyKey);
        validRequest.setSourceAccountId(UUID.randomUUID());
        validRequest.setDestinationAccountId(UUID.randomUUID());
        validRequest.setAmount(new BigDecimal("100.00"));
        validRequest.setCurrency("GBP");
        validRequest.setReference("Test payment");
    }

    @Nested
    @DisplayName("initiatePayment")
    class InitiatePayment {

        @Test
        @DisplayName("should create new payment and publish Kafka event")
        void shouldCreateNewPaymentAndPublishEvent() {
            // Arrange
            var savedPayment = buildPayment(Payment.PaymentStatus.PENDING);
            var expectedResponse = buildResponse(savedPayment);

            when(paymentRepository.findByIdempotencyKey(idempotencyKey)).thenReturn(Optional.empty());
            when(paymentRepository.save(any(Payment.class))).thenReturn(savedPayment);
            when(paymentMapper.toResponse(savedPayment)).thenReturn(expectedResponse);

            // Act
            PaymentResponse result = paymentService.initiatePayment(validRequest);

            // Assert
            assertThat(result).isEqualTo(expectedResponse);
            verify(paymentRepository).save(any(Payment.class));
            verify(eventPublisher).publishPaymentInitiated(any());
        }

        @Test
        @DisplayName("should return existing payment on duplicate idempotency key (no reprocessing)")
        void shouldReturnExistingPaymentOnDuplicateKey() {
            // Arrange
            var existingPayment = buildPayment(Payment.PaymentStatus.COMPLETED);
            var existingResponse = buildResponse(existingPayment);

            when(paymentRepository.findByIdempotencyKey(idempotencyKey))
                    .thenReturn(Optional.of(existingPayment));
            when(paymentMapper.toResponse(existingPayment)).thenReturn(existingResponse);

            // Act
            PaymentResponse result = paymentService.initiatePayment(validRequest);

            // Assert — no save, no Kafka publish for duplicates
            assertThat(result).isEqualTo(existingResponse);
            verify(paymentRepository, never()).save(any());
            verify(eventPublisher, never()).publishPaymentInitiated(any());
        }

        @Test
        @DisplayName("should set correct payment fields on save")
        void shouldSetCorrectFieldsOnSave() {
            var savedPayment = buildPayment(Payment.PaymentStatus.PENDING);
            when(paymentRepository.findByIdempotencyKey(idempotencyKey)).thenReturn(Optional.empty());
            when(paymentRepository.save(any(Payment.class))).thenReturn(savedPayment);
            when(paymentMapper.toResponse(any())).thenReturn(buildResponse(savedPayment));

            paymentService.initiatePayment(validRequest);

            ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
            verify(paymentRepository).save(captor.capture());

            Payment captured = captor.getValue();
            assertThat(captured.getIdempotencyKey()).isEqualTo(idempotencyKey);
            assertThat(captured.getAmount()).isEqualByComparingTo("100.00");
            assertThat(captured.getCurrency()).isEqualTo("GBP");
            assertThat(captured.getStatus()).isEqualTo(Payment.PaymentStatus.PENDING);
        }
    }

    @Nested
    @DisplayName("completePayment")
    class CompletePayment {

        @Test
        @DisplayName("should complete a PROCESSING payment")
        void shouldCompleteProcessingPayment() {
            var payment = buildPayment(Payment.PaymentStatus.PROCESSING);
            when(paymentRepository.findById(payment.getId())).thenReturn(Optional.of(payment));
            when(paymentRepository.save(any())).thenReturn(payment);

            paymentService.completePayment(payment.getId());

            assertThat(payment.getStatus()).isEqualTo(Payment.PaymentStatus.COMPLETED);
            verify(eventPublisher).publishPaymentProcessed(
                    eq(payment.getId()),
                    eq(com.modulr.common.events.PaymentProcessedEvent.PaymentStatus.COMPLETED),
                    isNull());
        }

        @Test
        @DisplayName("should be a no-op if payment is already terminal")
        void shouldBeNoOpIfAlreadyTerminal() {
            var payment = buildPayment(Payment.PaymentStatus.COMPLETED);
            when(paymentRepository.findById(payment.getId())).thenReturn(Optional.of(payment));

            paymentService.completePayment(payment.getId());

            verify(paymentRepository, never()).save(any());
            verify(eventPublisher, never()).publishPaymentProcessed(any(), any(), any());
        }
    }

    @Nested
    @DisplayName("failPayment")
    class FailPayment {

        @Test
        @DisplayName("should mark payment as failed with reason")
        void shouldMarkPaymentAsFailed() {
            var payment = buildPayment(Payment.PaymentStatus.PROCESSING);
            when(paymentRepository.findById(payment.getId())).thenReturn(Optional.of(payment));
            when(paymentRepository.save(any())).thenReturn(payment);

            paymentService.failPayment(payment.getId(), "Insufficient funds");

            assertThat(payment.getStatus()).isEqualTo(Payment.PaymentStatus.FAILED);
            assertThat(payment.getFailureReason()).isEqualTo("Insufficient funds");
        }
    }

    // --- helpers ---

    private Payment buildPayment(Payment.PaymentStatus status) {
        return Payment.builder()
                .id(UUID.randomUUID())
                .idempotencyKey(idempotencyKey)
                .sourceAccountId(validRequest.getSourceAccountId())
                .destinationAccountId(validRequest.getDestinationAccountId())
                .amount(validRequest.getAmount())
                .currency(validRequest.getCurrency())
                .reference(validRequest.getReference())
                .status(status)
                .version(0L)
                .build();
    }

    private PaymentResponse buildResponse(Payment payment) {
        return PaymentResponse.builder()
                .id(payment.getId())
                .status(payment.getStatus().name())
                .amount(payment.getAmount())
                .currency(payment.getCurrency())
                .build();
    }
}
