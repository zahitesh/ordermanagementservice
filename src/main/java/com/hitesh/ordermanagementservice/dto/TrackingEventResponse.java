package com.hitesh.ordermanagementservice.dto;

import com.hitesh.ordermanagementservice.model.OrderStatus;

import java.time.Instant;
import java.util.UUID;

public record TrackingEventResponse(
        UUID id,
        OrderStatus status,
        String location,
        String description,
        String updatedBy,
        Instant timestamp
) {
}
