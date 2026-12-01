package com.hitesh.ordermanagementservice.dto;

import com.hitesh.ordermanagementservice.model.OrderStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderTrackingResponse(
        UUID orderId,
        String orderNumber,
        String trackingNumber,
        String carrier,
        OrderStatus currentStatus,
        Instant estimatedDeliveryAt,
        Instant deliveredAt,
        DeliveryAddressDto deliveryAddress,
        List<TrackingEventResponse> timeline
) {
}
