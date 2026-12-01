package com.hitesh.ordermanagementservice.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app")
public class OrderProperties {

    private Order order = new Order();
    private Kafka kafka = new Kafka();
    private ProductCatalog productCatalog = new ProductCatalog();
    private Security security = new Security();

    @Getter
    @Setter
    public static class Security {
        private boolean requireAuth = true;
        private String jwtSecret = "scaler-ecomm-super-secret-jwt-key-2026";
        private String internalServiceSecret = "scaler-ecomm-internal-secret-2026";
    }

    @Getter
    @Setter
    public static class ProductCatalog {
        private String baseUrl = "http://localhost:8082";
    }

    @Getter
    @Setter
    public static class Order {
        private int estimatedDeliveryDays = 5;
        private String defaultCarrier = "MockExpress Logistics";
        private String defaultCurrency = "USD";
    }

    @Getter
    @Setter
    public static class Kafka {
        private Topics topics = new Topics();

        @Getter
        @Setter
        public static class Topics {
            private String paymentRequested = "order.payment.requested";
            private String paymentEvents = "payment.events";
            private String orderStatusUpdated = "order.status.updated";
            private String userVerificationRequested = "order.user.verification.requested";
            private String userEvents = "user.events";
        }
    }
}
