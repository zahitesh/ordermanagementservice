package com.hitesh.ordermanagementservice.kafka;

import com.hitesh.ordermanagementservice.config.OrderProperties;
import com.hitesh.ordermanagementservice.kafka.event.PaymentEvent;
import com.hitesh.ordermanagementservice.kafka.event.UserEvent;
import com.hitesh.ordermanagementservice.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderKafkaConsumer {

    private final ObjectMapper objectMapper;
    private final OrderService orderService;
    private final OrderProperties orderProperties;

    @KafkaListener(
            topics = "${app.kafka.topics.payment-events:payment.events}",
            groupId = "${spring.kafka.consumer.group-id:order-management-group}"
    )
    public void onPaymentEvent(String payload) {
        try {
            PaymentEvent event = objectMapper.readValue(payload, PaymentEvent.class);
            log.info("Received payment event type={} orderNumber={} eventId={}",
                    event.eventType(), event.orderNumber(), event.eventId());
            orderService.handlePaymentEvent(event, orderProperties.getKafka().getTopics().getPaymentEvents());
        } catch (Exception ex) {
            log.error("Failed to process payment event payload: {}", ex.getMessage(), ex);
        }
    }

    @KafkaListener(
            topics = "${app.kafka.topics.user-events:user.events}",
            groupId = "${spring.kafka.consumer.group-id:order-management-group}"
    )
    public void onUserEvent(String payload) {
        try {
            UserEvent event = objectMapper.readValue(payload, UserEvent.class);
            log.info("Received user event type={} userId={} eventId={}",
                    event.eventType(), event.userId(), event.eventId());
            orderService.handleUserEvent(event, orderProperties.getKafka().getTopics().getUserEvents());
        } catch (Exception ex) {
            log.error("Failed to process user event payload: {}", ex.getMessage(), ex);
        }
    }
}
