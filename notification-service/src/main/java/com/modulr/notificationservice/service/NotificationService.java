package com.modulr.notificationservice.service;

import com.modulr.common.events.PaymentInitiatedEvent;
import com.modulr.common.events.PaymentProcessedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Dispatches notifications for payment lifecycle events.
 *
 * Currently logs — plug in email/SMS/push providers here.
 */
@Slf4j
@Service
public class NotificationService {

    public void notifyPaymentInitiated(PaymentInitiatedEvent event) {
        log.info("[NOTIFY] Payment initiated: paymentId={}, amount={} {}, from={} to={}",
                event.getPaymentId(),
                event.getAmount(),
                event.getCurrency(),
                event.getSourceAccountId(),
                event.getDestinationAccountId());

        // TODO: send email/SMS to account holder
    }

    public void notifyPaymentProcessed(PaymentProcessedEvent event) {
        switch (event.getStatus()) {
            case COMPLETED -> log.info("[NOTIFY] Payment completed: paymentId={}", event.getPaymentId());
            case FAILED    -> log.warn("[NOTIFY] Payment failed: paymentId={}, reason={}",
                                        event.getPaymentId(), event.getFailureReason());
            case REVERSED  -> log.info("[NOTIFY] Payment reversed: paymentId={}", event.getPaymentId());
        }
        // TODO: dispatch notification to customer
    }
}
