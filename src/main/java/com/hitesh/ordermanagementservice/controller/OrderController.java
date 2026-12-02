package com.hitesh.ordermanagementservice.controller;

import com.hitesh.ordermanagementservice.dto.CancelOrderRequest;
import com.hitesh.ordermanagementservice.dto.CreateOrderRequest;
import com.hitesh.ordermanagementservice.dto.OrderConfirmationResponse;
import com.hitesh.ordermanagementservice.dto.OrderResponse;
import com.hitesh.ordermanagementservice.dto.OrderTrackingResponse;
import com.hitesh.ordermanagementservice.dto.PagedOrderHistoryResponse;
import com.hitesh.ordermanagementservice.dto.UpdateTrackingStatusRequest;
import com.hitesh.ordermanagementservice.model.OrderStatus;
import com.hitesh.ordermanagementservice.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @PostMapping
    public ResponseEntity<OrderResponse> createOrder(
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @Valid @RequestBody CreateOrderRequest request
    ) {
        String effectiveUserId = resolveUserId(request.userId(), headerUserId);
        return ResponseEntity.status(HttpStatus.CREATED).body(orderService.createOrder(effectiveUserId, request));
    }

    @GetMapping
    public ResponseEntity<PagedOrderHistoryResponse> getOrderHistory(
            @RequestParam(required = false) String userId,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        String effectiveUserId = resolveUserId(userId, headerUserId);
        return ResponseEntity.ok(orderService.getOrderHistory(effectiveUserId, status, page, size));
    }

    @GetMapping("/{orderNumber}")
    public ResponseEntity<OrderResponse> getOrderByNumber(@PathVariable String orderNumber) {
        return ResponseEntity.ok(orderService.getOrderByNumber(orderNumber));
    }

    @GetMapping("/id/{orderId}")
    public ResponseEntity<OrderResponse> getOrderById(@PathVariable UUID orderId) {
        return ResponseEntity.ok(orderService.getOrderById(orderId));
    }

    @GetMapping("/{orderNumber}/confirmation")
    public ResponseEntity<OrderConfirmationResponse> getOrderConfirmation(@PathVariable String orderNumber) {
        return ResponseEntity.ok(orderService.getOrderConfirmation(orderNumber));
    }

    @GetMapping("/{orderNumber}/tracking")
    public ResponseEntity<OrderTrackingResponse> getOrderTracking(@PathVariable String orderNumber) {
        return ResponseEntity.ok(orderService.getOrderTracking(orderNumber));
    }

    @GetMapping("/tracking/{trackingNumber}")
    public ResponseEntity<OrderTrackingResponse> getOrderTrackingByNumber(@PathVariable String trackingNumber) {
        return ResponseEntity.ok(orderService.getOrderTrackingByTrackingNumber(trackingNumber));
    }

    @PatchMapping("/{orderNumber}/tracking")
    public ResponseEntity<OrderTrackingResponse> updateTrackingStatus(
            @PathVariable String orderNumber,
            @Valid @RequestBody UpdateTrackingStatusRequest request
    ) {
        return ResponseEntity.ok(orderService.updateTrackingStatus(orderNumber, request));
    }

    @PostMapping("/{orderNumber}/cancel")
    public ResponseEntity<OrderResponse> cancelOrder(
            @PathVariable String orderNumber,
            @Valid @RequestBody CancelOrderRequest request
    ) {
        return ResponseEntity.ok(orderService.cancelOrder(orderNumber, request));
    }

    private String resolveUserId(String primary, String fallback) {
        if (primary != null && !primary.isBlank()) {
            return primary.trim();
        }
        if (fallback != null && !fallback.isBlank()) {
            return fallback.trim();
        }
        return null;
    }
}
