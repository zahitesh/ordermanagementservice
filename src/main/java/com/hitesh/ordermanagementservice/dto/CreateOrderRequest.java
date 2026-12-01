package com.hitesh.ordermanagementservice.dto;

import com.hitesh.ordermanagementservice.model.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

public record CreateOrderRequest(
        String userId,
        @Email(message = "Invalid user email format")
        String userEmail,
        @NotEmpty(message = "Order must contain at least one item")
        @Valid
        List<OrderItemRequest> items,
        @NotNull(message = "Delivery address is required")
        @Valid
        DeliveryAddressDto deliveryAddress,
        @NotNull(message = "Payment method is required")
        PaymentMethod paymentMethod,
        PaymentInstrumentDetails paymentInstrument,
        @DecimalMin(value = "0.00", message = "Shipping fee cannot be negative")
        BigDecimal shippingFee,
        @DecimalMin(value = "0.00", message = "Tax amount cannot be negative")
        BigDecimal taxAmount,
        @DecimalMin(value = "0.00", message = "Discount cannot be negative")
        BigDecimal discountTotal,
        String currency,
        String orderNotes,
        Boolean requestPaymentProcessing
) {
    public record PaymentInstrumentDetails(
            String cardNumber,
            String cardLast4,
            String cardHolderName,
            String cardBrand,
            Integer expiryMonth,
            Integer expiryYear,
            String cvv,
            String upiId,
            String bankCode,
            String bankName,
            String walletProvider,
            String walletPhone,
            String bnplProvider,
            String preferredGateway,
            Boolean simulateFailure
    ) {
    }
}
