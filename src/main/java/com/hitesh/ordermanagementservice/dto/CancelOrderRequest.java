package com.hitesh.ordermanagementservice.dto;

import jakarta.validation.constraints.NotBlank;

public record CancelOrderRequest(
        @NotBlank(message = "Cancellation reason is required")
        String reason,
        String cancelledBy
) {
}
