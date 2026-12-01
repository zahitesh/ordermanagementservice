package com.hitesh.ordermanagementservice.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record OrderItemResponse(
        UUID id,
        String productId,
        String sku,
        String productName,
        String imageUrl,
        Integer quantity,
        BigDecimal unitPrice,
        BigDecimal originalUnitPrice,
        BigDecimal lineTotal
) {
}
