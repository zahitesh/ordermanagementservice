package com.hitesh.ordermanagementservice.kafka.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentEvent(
        String eventId,
        String eventType,
        UUID paymentId,
        String transactionId,
        String receiptNumber,
        String orderId,
        String orderNumber,
        String userId,
        String userEmail,
        BigDecimal amount,
        String currency,
        String paymentMethod,
        String paymentStatus,
        String maskedAccount,
        String gatewayCode,
        String failureReason,
        Instant occurredAt
) {
}
