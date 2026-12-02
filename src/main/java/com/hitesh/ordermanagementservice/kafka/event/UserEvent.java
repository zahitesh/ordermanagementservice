package com.hitesh.ordermanagementservice.kafka.event;

import java.time.Instant;

public record UserEvent(
        String eventId,
        String eventType,
        String userId,
        String email,
        String fullName,
        Boolean verified,
        Boolean active,
        String reason,
        Instant occurredAt
) {
}
