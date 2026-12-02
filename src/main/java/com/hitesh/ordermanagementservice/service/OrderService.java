package com.hitesh.ordermanagementservice.service;

import com.hitesh.ordermanagementservice.client.ProductCatalogClient;
import com.hitesh.ordermanagementservice.config.OrderProperties;
import com.hitesh.ordermanagementservice.dto.CancelOrderRequest;
import com.hitesh.ordermanagementservice.dto.CreateOrderRequest;
import com.hitesh.ordermanagementservice.dto.OrderConfirmationResponse;
import com.hitesh.ordermanagementservice.dto.OrderItemRequest;
import com.hitesh.ordermanagementservice.dto.OrderResponse;
import com.hitesh.ordermanagementservice.dto.OrderTrackingResponse;
import com.hitesh.ordermanagementservice.dto.PagedOrderHistoryResponse;
import com.hitesh.ordermanagementservice.dto.UpdateTrackingStatusRequest;
import com.hitesh.ordermanagementservice.exception.InvalidOrderStateException;
import com.hitesh.ordermanagementservice.exception.ResourceNotFoundException;
import com.hitesh.ordermanagementservice.kafka.OrderEventProducer;
import com.hitesh.ordermanagementservice.kafka.event.OrderPaymentRequestedEvent;
import com.hitesh.ordermanagementservice.kafka.event.OrderStatusUpdatedEvent;
import com.hitesh.ordermanagementservice.kafka.event.PaymentEvent;
import com.hitesh.ordermanagementservice.kafka.event.UserEvent;
import com.hitesh.ordermanagementservice.kafka.event.UserVerificationRequestedEvent;
import com.hitesh.ordermanagementservice.mapper.OrderMapper;
import com.hitesh.ordermanagementservice.model.Order;
import com.hitesh.ordermanagementservice.model.OrderItem;
import com.hitesh.ordermanagementservice.model.OrderStatus;
import com.hitesh.ordermanagementservice.model.OrderTrackingEvent;
import com.hitesh.ordermanagementservice.model.PaymentMethod;
import com.hitesh.ordermanagementservice.model.ProcessedKafkaEvent;
import com.hitesh.ordermanagementservice.model.UserVerificationStatus;
import com.hitesh.ordermanagementservice.repository.OrderRepository;
import com.hitesh.ordermanagementservice.repository.ProcessedKafkaEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private static final DateTimeFormatter DATE_PART_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final Set<OrderStatus> TERMINAL_OR_SHIPPED_STATUSES = EnumSet.of(
            OrderStatus.SHIPPED,
            OrderStatus.OUT_FOR_DELIVERY,
            OrderStatus.DELIVERED,
            OrderStatus.CANCELLED,
            OrderStatus.REFUNDED
    );
    private static final Set<OrderStatus> TERMINAL_STATUSES = EnumSet.of(
            OrderStatus.DELIVERED,
            OrderStatus.CANCELLED,
            OrderStatus.REFUNDED
    );

    private final OrderRepository orderRepository;
    private final ProcessedKafkaEventRepository processedKafkaEventRepository;
    private final OrderMapper orderMapper;
    private final OrderEventProducer orderEventProducer;
    private final OrderProperties orderProperties;
    private final ProductCatalogClient productCatalogClient;

    @Transactional
    public OrderResponse createOrder(String effectiveUserId, CreateOrderRequest request) {
        String normalizedUserId = normalizeUserId(effectiveUserId);
        String userEmail = resolveUserEmail(request);
        String currency = trimToNull(request.currency()) != null
                ? request.currency().trim().toUpperCase()
                : orderProperties.getOrder().getDefaultCurrency();

        BigDecimal subtotal = BigDecimal.ZERO;
        Order order = Order.builder()
                .orderNumber(generateCode("ORD"))
                .userId(normalizedUserId)
                .userEmail(userEmail)
                .userVerified(false)
                .userVerificationStatus(UserVerificationStatus.PENDING)
                .paymentMethod(request.paymentMethod())
                .currency(currency)
                .deliveryAddress(orderMapper.toDeliveryAddress(request.deliveryAddress()))
                .orderNotes(trimToNull(request.orderNotes()))
                .trackingNumber(generateTrackingNumber())
                .carrier(orderProperties.getOrder().getDefaultCarrier())
                .estimatedDeliveryAt(Instant.now().plus(orderProperties.getOrder().getEstimatedDeliveryDays(), ChronoUnit.DAYS))
                .build();

        for (OrderItemRequest itemReq : request.items()) {
            BigDecimal unitPrice = itemReq.unitPrice().setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(itemReq.quantity())).setScale(2, RoundingMode.HALF_UP);
            subtotal = subtotal.add(lineTotal);

            OrderItem item = OrderItem.builder()
                    .productId(itemReq.productId().trim())
                    .sku(trimToNull(itemReq.sku()))
                    .productName(itemReq.productName().trim())
                    .imageUrl(trimToNull(itemReq.imageUrl()))
                    .quantity(itemReq.quantity())
                    .unitPrice(unitPrice)
                    .originalUnitPrice(itemReq.originalUnitPrice() != null
                            ? itemReq.originalUnitPrice().setScale(2, RoundingMode.HALF_UP)
                            : unitPrice)
                    .lineTotal(lineTotal)
                    .build();
            order.addItem(item);
        }

        BigDecimal discountTotal = defaultZero(request.discountTotal());
        BigDecimal shippingFee = defaultZero(request.shippingFee());
        BigDecimal taxAmount = defaultZero(request.taxAmount());
        BigDecimal totalAmount = subtotal.subtract(discountTotal).add(shippingFee).add(taxAmount)
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        order.setSubtotal(subtotal.setScale(2, RoundingMode.HALF_UP));
        order.setDiscountTotal(discountTotal);
        order.setShippingFee(shippingFee);
        order.setTaxAmount(taxAmount);
        order.setTotalAmount(totalAmount);

        Instant now = Instant.now();
        boolean isCod = request.paymentMethod() == PaymentMethod.CASH_ON_DELIVERY;

        // Reserve inventory upfront so concurrent orders cannot oversell before payment completes
        boolean reservedStock = productCatalogClient.adjustStockForItems(order.getItems(), true);
        order.setStockDeducted(reservedStock);

        if (isCod) {
            order.setStatus(OrderStatus.CONFIRMED);
            order.setPaymentStatus("PENDING_ON_DELIVERY");
            order.setConfirmationNumber(generateCode("CONF"));
            order.setConfirmedAt(now);
            order.addTrackingEvent(OrderTrackingEvent.builder()
                    .status(OrderStatus.CONFIRMED)
                    .location("Order Fulfillment Center")
                    .description("Order confirmed with Cash on Delivery.")
                    .updatedBy("order-management-service")
                    .eventTimestamp(now)
                    .build());
        } else {
            order.setStatus(OrderStatus.PENDING_PAYMENT);
            order.setPaymentStatus("PENDING");
            order.addTrackingEvent(OrderTrackingEvent.builder()
                    .status(OrderStatus.PENDING_PAYMENT)
                    .location("Order Management System")
                    .description("Order created. Awaiting payment verification from Payment Service.")
                    .updatedBy("order-management-service")
                    .eventTimestamp(now)
                    .build());
        }

        Order savedOrder = orderRepository.save(order);

        publishStatusEvent(savedOrder, null, "Order Management System",
                isCod ? "Order confirmed (COD)" : "Order placed, awaiting payment");

        orderEventProducer.publishUserVerificationRequested(new UserVerificationRequestedEvent(
                UUID.randomUUID().toString(),
                savedOrder.getId(),
                savedOrder.getOrderNumber(),
                savedOrder.getUserId(),
                savedOrder.getUserEmail(),
                now
        ));

        boolean shouldRequestPayment = request.requestPaymentProcessing() == null || request.requestPaymentProcessing();
        if (!isCod && shouldRequestPayment) {
            orderEventProducer.publishPaymentRequested(new OrderPaymentRequestedEvent(
                    UUID.randomUUID().toString(),
                    savedOrder.getId(),
                    savedOrder.getOrderNumber(),
                    savedOrder.getUserId(),
                    savedOrder.getUserEmail(),
                    savedOrder.getTotalAmount(),
                    savedOrder.getCurrency(),
                    savedOrder.getPaymentMethod(),
                    request.paymentInstrument(),
                    now
            ));
        }

        return orderMapper.toOrderResponse(savedOrder);
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderByNumber(String orderNumber) {
        return orderMapper.toOrderResponse(findByOrderNumberOrThrow(orderNumber));
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderById(UUID orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with id: " + orderId));
        return orderMapper.toOrderResponse(order);
    }

    @Transactional(readOnly = true)
    public OrderConfirmationResponse getOrderConfirmation(String orderNumber) {
        Order order = findByOrderNumberOrThrow(orderNumber);
        return orderMapper.toConfirmationResponse(order);
    }

    @Transactional(readOnly = true)
    public PagedOrderHistoryResponse getOrderHistory(String userId, OrderStatus status, int page, int size) {
        String normalizedUserId = normalizeUserId(userId);
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(safePage, safeSize);

        Page<Order> ordersPage = status == null
                ? orderRepository.findByUserIdOrderByCreatedAtDesc(normalizedUserId, pageable)
                : orderRepository.findByUserIdAndStatusOrderByCreatedAtDesc(normalizedUserId, status, pageable);

        List<OrderResponse> responses = ordersPage.getContent().stream()
                .map(orderMapper::toOrderResponse)
                .toList();

        return new PagedOrderHistoryResponse(
                responses,
                ordersPage.getNumber(),
                ordersPage.getSize(),
                ordersPage.getTotalElements(),
                ordersPage.getTotalPages(),
                ordersPage.isLast()
        );
    }

    @Transactional(readOnly = true)
    public OrderTrackingResponse getOrderTracking(String orderNumber) {
        Order order = findByOrderNumberOrThrow(orderNumber);
        return orderMapper.toTrackingResponse(order);
    }

    @Transactional(readOnly = true)
    public OrderTrackingResponse getOrderTrackingByTrackingNumber(String trackingNumber) {
        Order order = orderRepository.findByTrackingNumber(trackingNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found for tracking number: " + trackingNumber));
        return orderMapper.toTrackingResponse(order);
    }

    @Transactional
    public OrderTrackingResponse updateTrackingStatus(String orderNumber, UpdateTrackingStatusRequest request) {
        Order order = findByOrderNumberOrThrow(orderNumber);
        OrderStatus previousStatus = order.getStatus();
        OrderStatus targetStatus = request.status();

        if (TERMINAL_STATUSES.contains(previousStatus)) {
            throw new InvalidOrderStateException("Cannot update tracking status for terminal order state: " + previousStatus);
        }
        if ((previousStatus == OrderStatus.PENDING_PAYMENT || previousStatus == OrderStatus.PAYMENT_FAILED)
                && targetStatus != OrderStatus.CANCELLED
                && targetStatus != OrderStatus.CONFIRMED) {
            throw new InvalidOrderStateException(
                    "Order cannot move to " + targetStatus + " before payment is confirmed (current: " + previousStatus + ")"
            );
        }

        Instant now = Instant.now();
        order.setStatus(targetStatus);
        if (trimToNull(request.carrier()) != null) {
            order.setCarrier(request.carrier().trim());
        }
        if (request.estimatedDeliveryAt() != null) {
            order.setEstimatedDeliveryAt(request.estimatedDeliveryAt());
        }
        if (targetStatus == OrderStatus.CONFIRMED && order.getConfirmedAt() == null) {
            order.setConfirmationNumber(generateCode("CONF"));
            order.setConfirmedAt(now);
        }
        if (targetStatus == OrderStatus.DELIVERED) {
            order.setDeliveredAt(now);
        }
        if (targetStatus == OrderStatus.CANCELLED && order.getCancelledAt() == null) {
            order.setCancelledAt(now);
            order.setCancellationReason(request.description().trim());
        }

        String location = trimToNull(request.location()) != null ? request.location().trim() : "Logistics Hub";
        String updatedBy = trimToNull(request.updatedBy()) != null ? request.updatedBy().trim() : "logistics-system";

        order.addTrackingEvent(OrderTrackingEvent.builder()
                .status(targetStatus)
                .location(location)
                .description(request.description().trim())
                .updatedBy(updatedBy)
                .eventTimestamp(now)
                .build());

        Order saved = orderRepository.save(order);
        publishStatusEvent(saved, previousStatus, location, request.description().trim());
        return orderMapper.toTrackingResponse(saved);
    }

    @Transactional
    public OrderResponse cancelOrder(String orderNumber, CancelOrderRequest request) {
        Order order = findByOrderNumberOrThrow(orderNumber);
        OrderStatus previousStatus = order.getStatus();

        if (TERMINAL_OR_SHIPPED_STATUSES.contains(previousStatus)) {
            throw new InvalidOrderStateException("Order cannot be cancelled in current status: " + previousStatus);
        }

        Instant now = Instant.now();
        order.setStatus(OrderStatus.CANCELLED);
        order.setCancelledAt(now);
        order.setCancellationReason(request.reason().trim());
        if (order.isStockDeducted()) {
            productCatalogClient.adjustStockForItems(order.getItems(), false);
            order.setStockDeducted(false);
        }

        String cancelledBy = trimToNull(request.cancelledBy()) != null ? request.cancelledBy().trim() : "customer";
        order.addTrackingEvent(OrderTrackingEvent.builder()
                .status(OrderStatus.CANCELLED)
                .location("Order Management System")
                .description("Order cancelled: " + request.reason().trim())
                .updatedBy(cancelledBy)
                .eventTimestamp(now)
                .build());

        Order saved = orderRepository.save(order);
        publishStatusEvent(saved, previousStatus, "Order Management System", "Order cancelled: " + request.reason().trim());
        return orderMapper.toOrderResponse(saved);
    }

    @Transactional
    public void handlePaymentEvent(PaymentEvent event, String topic) {
        if (event == null || event.eventId() == null) {
            return;
        }
        if (processedKafkaEventRepository.existsById(event.eventId())) {
            log.info("Skipping duplicate payment Kafka eventId={}", event.eventId());
            return;
        }

        Order order = resolveOrderForPaymentEvent(event);
        if (order == null) {
            log.warn("Received payment event {} for unknown orderNumber={} orderId={}",
                    event.eventType(), event.orderNumber(), event.orderId());
            markEventProcessed(event.eventId(), topic);
            return;
        }

        OrderStatus previousStatus = order.getStatus();
        Instant now = event.occurredAt() != null ? event.occurredAt() : Instant.now();
        String eventType = event.eventType() != null ? event.eventType().toUpperCase() : "";

        switch (eventType) {
            case "PAYMENT_CONFIRMED" -> {
                if (order.getStatus() == OrderStatus.PENDING_PAYMENT || order.getStatus() == OrderStatus.PAYMENT_FAILED) {
                    order.setStatus(OrderStatus.CONFIRMED);
                    if (order.getConfirmationNumber() == null) {
                        order.setConfirmationNumber(generateCode("CONF"));
                    }
                    if (order.getConfirmedAt() == null) {
                        order.setConfirmedAt(now);
                    }
                    order.setPaymentStatus("PAID");
                    order.setPaymentTransactionId(event.transactionId());
                    order.setPaymentReceiptNumber(event.receiptNumber());
                    if (order.getEstimatedDeliveryAt() == null) {
                        order.setEstimatedDeliveryAt(now.plus(orderProperties.getOrder().getEstimatedDeliveryDays(), ChronoUnit.DAYS));
                    }
                    if (!order.isStockDeducted()) {
                        order.setStockDeducted(productCatalogClient.adjustStockForItems(order.getItems(), true));
                    }

                    String desc = "Payment confirmed via " + safeStr(event.gatewayCode(), "payment-gateway")
                            + " (Txn: " + safeStr(event.transactionId(), "N/A")
                            + ", Receipt: " + safeStr(event.receiptNumber(), "N/A") + ").";
                    order.addTrackingEvent(OrderTrackingEvent.builder()
                            .status(OrderStatus.CONFIRMED)
                            .location("Payment Verification Gateway")
                            .description(desc)
                            .updatedBy("payment-service")
                            .eventTimestamp(now)
                            .build());
                    orderRepository.save(order);
                    publishStatusEvent(order, previousStatus, "Payment Verification Gateway", desc);
                }
            }
            case "PAYMENT_FAILED" -> {
                if (order.getStatus() == OrderStatus.PENDING_PAYMENT) {
                    order.setStatus(OrderStatus.PAYMENT_FAILED);
                    order.setPaymentStatus("FAILED");
                    order.setPaymentTransactionId(event.transactionId());
                    if (order.isStockDeducted()) {
                        productCatalogClient.adjustStockForItems(order.getItems(), false);
                        order.setStockDeducted(false);
                    }
                    String desc = "Payment failed: " + safeStr(event.failureReason(), "Gateway declined transaction");
                    order.addTrackingEvent(OrderTrackingEvent.builder()
                            .status(OrderStatus.PAYMENT_FAILED)
                            .location("Payment Verification Gateway")
                            .description(desc)
                            .updatedBy("payment-service")
                            .eventTimestamp(now)
                            .build());
                    orderRepository.save(order);
                    publishStatusEvent(order, previousStatus, "Payment Verification Gateway", desc);
                }
            }
            case "PAYMENT_REFUNDED" -> {
                if (order.getStatus() != OrderStatus.REFUNDED) {
                    order.setStatus(OrderStatus.REFUNDED);
                    order.setPaymentStatus("REFUNDED");
                    String desc = "Payment refunded (Txn: " + safeStr(event.transactionId(), "N/A") + ").";
                    order.addTrackingEvent(OrderTrackingEvent.builder()
                            .status(OrderStatus.REFUNDED)
                            .location("Payment Verification Gateway")
                            .description(desc)
                            .updatedBy("payment-service")
                            .eventTimestamp(now)
                            .build());
                    orderRepository.save(order);
                    publishStatusEvent(order, previousStatus, "Payment Verification Gateway", desc);
                }
            }
            default -> log.info("Ignoring unhandled payment eventType={} for order={}", eventType, order.getOrderNumber());
        }

        markEventProcessed(event.eventId(), topic);
    }

    @Transactional
    public void handleUserEvent(UserEvent event, String topic) {
        if (event == null || event.eventId() == null) {
            return;
        }
        if (processedKafkaEventRepository.existsById(event.eventId())) {
            log.info("Skipping duplicate user Kafka eventId={}", event.eventId());
            return;
        }

        if (event.userId() != null && !event.userId().isBlank()) {
            boolean isVerified = Boolean.TRUE.equals(event.verified()) && !Boolean.FALSE.equals(event.active());
            UserVerificationStatus verificationStatus = isVerified
                    ? UserVerificationStatus.VERIFIED
                    : UserVerificationStatus.REJECTED;

            int updatedCount = orderRepository.updateUserVerificationForUser(
                    event.userId().trim(),
                    isVerified,
                    verificationStatus,
                    trimToNull(event.email()),
                    Instant.now()
            );
            if (updatedCount > 0) {
                log.info("Updated user verification status={} on {} order(s) for userId={}",
                        verificationStatus, updatedCount, event.userId());
            }
        }

        markEventProcessed(event.eventId(), topic);
    }

    private Order resolveOrderForPaymentEvent(PaymentEvent event) {
        if (trimToNull(event.orderNumber()) != null) {
            return orderRepository.findByOrderNumber(event.orderNumber().trim()).orElse(null);
        }
        if (trimToNull(event.orderId()) != null) {
            try {
                return orderRepository.findById(UUID.fromString(event.orderId().trim())).orElse(null);
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
        return null;
    }

    private void markEventProcessed(String eventId, String topic) {
        processedKafkaEventRepository.save(new ProcessedKafkaEvent(eventId, topic, Instant.now()));
    }

    private void publishStatusEvent(Order order, OrderStatus previousStatus, String location, String description) {
        orderEventProducer.publishOrderStatusUpdated(new OrderStatusUpdatedEvent(
                UUID.randomUUID().toString(),
                order.getId(),
                order.getOrderNumber(),
                order.getConfirmationNumber(),
                order.getUserId(),
                order.getUserEmail(),
                previousStatus,
                order.getStatus(),
                order.getPaymentStatus(),
                order.getTrackingNumber(),
                order.getCarrier(),
                location,
                description,
                order.getTotalAmount(),
                order.getCurrency(),
                Instant.now()
        ));
    }

    private Order findByOrderNumberOrThrow(String orderNumber) {
        return orderRepository.findByOrderNumber(orderNumber.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderNumber));
    }

    private String normalizeUserId(String userId) {
        String trimmed = trimToNull(userId);
        if (trimmed == null) {
            throw new IllegalArgumentException("User ID is required (provide in request or X-User-Id header)");
        }
        return trimmed;
    }

    private String resolveUserEmail(CreateOrderRequest request) {
        if (trimToNull(request.userEmail()) != null) {
            return request.userEmail().trim();
        }
        if (request.deliveryAddress() != null && trimToNull(request.deliveryAddress().email()) != null) {
            return request.deliveryAddress().email().trim();
        }
        return null;
    }

    private BigDecimal defaultZero(BigDecimal value) {
        return value != null ? value.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    private String generateCode(String prefix) {
        String datePart = LocalDate.now(ZoneOffset.UTC).format(DATE_PART_FORMAT);
        String randomPart = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        return prefix + "-" + datePart + "-" + randomPart;
    }

    private String generateTrackingNumber() {
        String randomPart = UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
        return "TRK-" + randomPart;
    }

    private String safeStr(String value, String fallback) {
        String trimmed = trimToNull(value);
        return trimmed != null ? trimmed : fallback;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
