package com.hitesh.ordermanagementservice.kafka;

import com.hitesh.ordermanagementservice.config.OrderProperties;
import com.hitesh.ordermanagementservice.kafka.event.OrderPaymentRequestedEvent;
import com.hitesh.ordermanagementservice.kafka.event.OrderStatusUpdatedEvent;
import com.hitesh.ordermanagementservice.kafka.event.UserVerificationRequestedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEventProducer {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final OrderProperties orderProperties;

    public void publishPaymentRequested(OrderPaymentRequestedEvent event) {
        sendEvent(
                orderProperties.getKafka().getTopics().getPaymentRequested(),
                event.orderNumber(),
                event
        );
    }

    public void publishOrderStatusUpdated(OrderStatusUpdatedEvent event) {
        sendEvent(
                orderProperties.getKafka().getTopics().getOrderStatusUpdated(),
                event.orderNumber(),
                event
        );
    }

    public void publishUserVerificationRequested(UserVerificationRequestedEvent event) {
        sendEvent(
                orderProperties.getKafka().getTopics().getUserVerificationRequested(),
                event.userId(),
                event
        );
    }

    private void sendEvent(String topic, String key, Object payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            kafkaTemplate.send(topic, key, json).whenComplete((result, ex) -> {
                if (ex != null) {
                    log.warn("Failed to publish Kafka event to topic={} key={}: {}", topic, key, ex.getMessage());
                } else {
                    log.info("Published Kafka event to topic={} key={}", topic, key);
                }
            });
        } catch (Exception ex) {
            log.warn("Error serializing Kafka payload for topic={} key={}: {}", topic, key, ex.getMessage());
        }
    }
}
