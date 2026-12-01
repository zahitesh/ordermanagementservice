package com.hitesh.ordermanagementservice.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record DeliveryAddressDto(
        @NotBlank(message = "Recipient full name is required")
        String fullName,
        @NotBlank(message = "Phone number is required")
        String phoneNumber,
        @Email(message = "Invalid email format")
        String email,
        @NotBlank(message = "Address line 1 is required")
        String addressLine1,
        String addressLine2,
        @NotBlank(message = "City is required")
        String city,
        @NotBlank(message = "State is required")
        String state,
        @NotBlank(message = "Postal code is required")
        String postalCode,
        @NotBlank(message = "Country is required")
        String country,
        String deliveryInstructions
) {
}
