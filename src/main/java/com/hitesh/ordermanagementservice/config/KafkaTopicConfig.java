package com.hitesh.ordermanagementservice.config;

import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
@RequiredArgsConstructor
public class KafkaTopicConfig {

    private final OrderProperties orderProperties;

    @Bean
    public NewTopic orderPaymentRequestedTopic() {
        return TopicBuilder.name(orderProperties.getKafka().getTopics().getPaymentRequested())
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic orderStatusUpdatedTopic() {
        return TopicBuilder.name(orderProperties.getKafka().getTopics().getOrderStatusUpdated())
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic userVerificationRequestedTopic() {
        return TopicBuilder.name(orderProperties.getKafka().getTopics().getUserVerificationRequested())
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic paymentEventsTopic() {
        return TopicBuilder.name(orderProperties.getKafka().getTopics().getPaymentEvents())
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic userEventsTopic() {
        return TopicBuilder.name(orderProperties.getKafka().getTopics().getUserEvents())
                .partitions(3)
                .replicas(1)
                .build();
    }
}
