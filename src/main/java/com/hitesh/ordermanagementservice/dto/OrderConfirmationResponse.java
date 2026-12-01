package com.hitesh.ordermanagementservice.dto;

import com.hitesh.ordermanagementservice.model.OrderStatus;
import com.hitesh.ordermanagementservice.model.PaymentMethod;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderConfirmationResponse(
        UUID orderId,
        String orderNumber,
        String confirmationNumber,
        OrderStatus status,
        boolean confirmed,
        String message,
        String userId,
        String userEmail,
        PaymentMethod paymentMethod,
        String paymentStatus,
        String paymentTransactionId,
        String paymentReceiptNumber,
        List<OrderItemResponse> items,
        DeliveryAddressDto deliveryAddress,
        OrderResponse.PricingSummary pricing,
        String trackingNumber,
        String carrier,
        Instant estimatedDeliveryAt,
        Instant confirmedAt,
        Instant createdAt
) {
}
