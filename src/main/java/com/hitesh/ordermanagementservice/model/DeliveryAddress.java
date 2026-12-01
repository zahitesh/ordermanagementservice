package com.hitesh.ordermanagementservice.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Embeddable
public class DeliveryAddress {

    @Column(name = "recipient_name", nullable = false, length = 150)
    private String fullName;

    @Column(name = "recipient_phone", nullable = false, length = 30)
    private String phoneNumber;

    @Column(name = "recipient_email", length = 255)
    private String email;

    @Column(name = "address_line1", nullable = false, length = 255)
    private String addressLine1;

    @Column(name = "address_line2", length = 255)
    private String addressLine2;

    @Column(name = "city", nullable = false, length = 100)
    private String city;

    @Column(name = "state", nullable = false, length = 100)
    private String state;

    @Column(name = "postal_code", nullable = false, length = 30)
    private String postalCode;

    @Column(name = "country", nullable = false, length = 100)
    private String country;

    @Column(name = "delivery_instructions", length = 500)
    private String deliveryInstructions;
}
