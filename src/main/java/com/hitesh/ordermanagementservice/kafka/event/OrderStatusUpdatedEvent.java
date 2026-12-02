package com.hitesh.ordermanagementservice.kafka.event;

import com.hitesh.ordermanagementservice.model.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderStatusUpdatedEvent(
        String eventId,
        UUID orderId,
        String orderNumber,
        String confirmationNumber,
        String userId,
        String userEmail,
        OrderStatus previousStatus,
        OrderStatus currentStatus,
        String paymentStatus,
        String trackingNumber,
        String carrier,
        String location,
        String description,
        BigDecimal totalAmount,
        String currency,
        Instant updatedAt
) {
}
