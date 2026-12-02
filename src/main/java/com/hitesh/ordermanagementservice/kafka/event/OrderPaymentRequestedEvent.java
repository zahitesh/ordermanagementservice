package com.hitesh.ordermanagementservice.kafka.event;

import com.hitesh.ordermanagementservice.dto.CreateOrderRequest;
import com.hitesh.ordermanagementservice.model.PaymentMethod;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderPaymentRequestedEvent(
        String eventId,
        UUID orderId,
        String orderNumber,
        String userId,
        String userEmail,
        BigDecimal amount,
        String currency,
        PaymentMethod paymentMethod,
        CreateOrderRequest.PaymentInstrumentDetails paymentInstrument,
        Instant requestedAt
) {
}
