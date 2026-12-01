package com.hitesh.ordermanagementservice.dto;

import com.hitesh.ordermanagementservice.model.OrderStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record UpdateTrackingStatusRequest(
        @NotNull(message = "Order status is required")
        OrderStatus status,
        String location,
        @NotBlank(message = "Tracking description is required")
        String description,
        String carrier,
        Instant estimatedDeliveryAt,
        String updatedBy
) {
}
