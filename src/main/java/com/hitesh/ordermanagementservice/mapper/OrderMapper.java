package com.hitesh.ordermanagementservice.mapper;

import com.hitesh.ordermanagementservice.dto.DeliveryAddressDto;
import com.hitesh.ordermanagementservice.dto.OrderConfirmationResponse;
import com.hitesh.ordermanagementservice.dto.OrderItemResponse;
import com.hitesh.ordermanagementservice.dto.OrderResponse;
import com.hitesh.ordermanagementservice.dto.OrderTrackingResponse;
import com.hitesh.ordermanagementservice.dto.TrackingEventResponse;
import com.hitesh.ordermanagementservice.model.DeliveryAddress;
import com.hitesh.ordermanagementservice.model.Order;
import com.hitesh.ordermanagementservice.model.OrderItem;
import com.hitesh.ordermanagementservice.model.OrderStatus;
import com.hitesh.ordermanagementservice.model.OrderTrackingEvent;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class OrderMapper {

    public OrderResponse toOrderResponse(Order order) {
        List<OrderItemResponse> itemDtos = toItemResponses(order.getItems());
        OrderResponse.PricingSummary pricing = toPricingSummary(order);
        OrderResponse.TrackingSummary tracking = new OrderResponse.TrackingSummary(
                order.getTrackingNumber(),
                order.getCarrier(),
                order.getStatus(),
                order.getEstimatedDeliveryAt(),
                order.getDeliveredAt()
        );

        return new OrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getConfirmationNumber(),
                order.getUserId(),
                order.getUserEmail(),
                order.isUserVerified(),
                order.getUserVerificationStatus(),
                order.getStatus(),
                order.getPaymentMethod(),
                order.getPaymentStatus(),
                order.getPaymentTransactionId(),
                order.getPaymentReceiptNumber(),
                itemDtos,
                toDeliveryAddressDto(order.getDeliveryAddress()),
                pricing,
                tracking,
                order.getOrderNotes(),
                order.getConfirmedAt(),
                order.getDeliveredAt(),
                order.getCancelledAt(),
                order.getCancellationReason(),
                order.getCreatedAt(),
                order.getUpdatedAt()
        );
    }

    public OrderConfirmationResponse toConfirmationResponse(Order order) {
        boolean isConfirmed = order.getConfirmedAt() != null
                || (order.getStatus() != OrderStatus.PENDING_PAYMENT && order.getStatus() != OrderStatus.PAYMENT_FAILED);

        String message = switch (order.getStatus()) {
            case PENDING_PAYMENT -> "Order created and awaiting payment confirmation.";
            case PAYMENT_FAILED -> "Order payment failed. Please retry payment to confirm your order.";
            case CANCELLED -> "Order has been cancelled.";
            case REFUNDED -> "Order payment was refunded and order is closed.";
            default -> "Order confirmed! Thank you for shopping with us.";
        };

        return new OrderConfirmationResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getConfirmationNumber(),
                order.getStatus(),
                isConfirmed,
                message,
                order.getUserId(),
                order.getUserEmail(),
                order.getPaymentMethod(),
                order.getPaymentStatus(),
                order.getPaymentTransactionId(),
                order.getPaymentReceiptNumber(),
                toItemResponses(order.getItems()),
                toDeliveryAddressDto(order.getDeliveryAddress()),
                toPricingSummary(order),
                order.getTrackingNumber(),
                order.getCarrier(),
                order.getEstimatedDeliveryAt(),
                order.getConfirmedAt(),
                order.getCreatedAt()
        );
    }

    public OrderTrackingResponse toTrackingResponse(Order order) {
        List<TrackingEventResponse> timeline = order.getTrackingEvents().stream()
                .map(this::toTrackingEventResponse)
                .toList();

        return new OrderTrackingResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getTrackingNumber(),
                order.getCarrier(),
                order.getStatus(),
                order.getEstimatedDeliveryAt(),
                order.getDeliveredAt(),
                toDeliveryAddressDto(order.getDeliveryAddress()),
                timeline
        );
    }

    public DeliveryAddress toDeliveryAddress(DeliveryAddressDto dto) {
        if (dto == null) {
            return null;
        }
        return DeliveryAddress.builder()
                .fullName(dto.fullName().trim())
                .phoneNumber(dto.phoneNumber().trim())
                .email(trimToNull(dto.email()))
                .addressLine1(dto.addressLine1().trim())
                .addressLine2(trimToNull(dto.addressLine2()))
                .city(dto.city().trim())
                .state(dto.state().trim())
                .postalCode(dto.postalCode().trim())
                .country(dto.country().trim())
                .deliveryInstructions(trimToNull(dto.deliveryInstructions()))
                .build();
    }

    public DeliveryAddressDto toDeliveryAddressDto(DeliveryAddress address) {
        if (address == null) {
            return null;
        }
        return new DeliveryAddressDto(
                address.getFullName(),
                address.getPhoneNumber(),
                address.getEmail(),
                address.getAddressLine1(),
                address.getAddressLine2(),
                address.getCity(),
                address.getState(),
                address.getPostalCode(),
                address.getCountry(),
                address.getDeliveryInstructions()
        );
    }

    private List<OrderItemResponse> toItemResponses(List<OrderItem> items) {
        return items.stream()
                .map(item -> new OrderItemResponse(
                        item.getId(),
                        item.getProductId(),
                        item.getSku(),
                        item.getProductName(),
                        item.getImageUrl(),
                        item.getQuantity(),
                        item.getUnitPrice(),
                        item.getOriginalUnitPrice(),
                        item.getLineTotal()
                ))
                .toList();
    }

    private OrderResponse.PricingSummary toPricingSummary(Order order) {
        int totalQuantity = order.getItems().stream()
                .mapToInt(item -> item.getQuantity() != null ? item.getQuantity() : 0)
                .sum();
        return new OrderResponse.PricingSummary(
                order.getItems().size(),
                totalQuantity,
                order.getSubtotal(),
                order.getDiscountTotal(),
                order.getShippingFee(),
                order.getTaxAmount(),
                order.getTotalAmount(),
                order.getCurrency()
        );
    }

    private TrackingEventResponse toTrackingEventResponse(OrderTrackingEvent event) {
        return new TrackingEventResponse(
                event.getId(),
                event.getStatus(),
                event.getLocation(),
                event.getDescription(),
                event.getUpdatedBy(),
                event.getEventTimestamp()
        );
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
