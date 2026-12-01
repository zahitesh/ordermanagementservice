package com.hitesh.ordermanagementservice.dto;

import java.util.List;

public record PagedOrderHistoryResponse(
        List<OrderResponse> orders,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean last
) {
}
