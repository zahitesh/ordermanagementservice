package com.hitesh.ordermanagementservice.dto;

import com.hitesh.ordermanagementservice.model.OrderStatus;
import com.hitesh.ordermanagementservice.model.PaymentMethod;
import com.hitesh.ordermanagementservice.model.UserVerificationStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderResponse(
        UUID id,
        String orderNumber,
        String confirmationNumber,
        String userId,
        String userEmail,
        boolean userVerified,
        UserVerificationStatus userVerificationStatus,
        OrderStatus status,
        PaymentMethod paymentMethod,
        String paymentStatus,
        String paymentTransactionId,
        String paymentReceiptNumber,
        List<OrderItemResponse> items,
        DeliveryAddressDto deliveryAddress,
        PricingSummary pricing,
        TrackingSummary tracking,
        String orderNotes,
        Instant confirmedAt,
        Instant deliveredAt,
        Instant cancelledAt,
        String cancellationReason,
        Instant createdAt,
        Instant updatedAt
) {
    public record PricingSummary(
            int itemCount,
            int totalQuantity,
            BigDecimal subtotal,
            BigDecimal discountTotal,
            BigDecimal shippingFee,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            String currency
    ) {
    }

    public record TrackingSummary(
            String trackingNumber,
            String carrier,
            OrderStatus currentStatus,
            Instant estimatedDeliveryAt,
            Instant deliveredAt
    ) {
    }
}
