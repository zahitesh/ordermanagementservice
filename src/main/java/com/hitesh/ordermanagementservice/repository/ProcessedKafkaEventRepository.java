package com.hitesh.ordermanagementservice.repository;

import com.hitesh.ordermanagementservice.model.ProcessedKafkaEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedKafkaEventRepository extends JpaRepository<ProcessedKafkaEvent, String> {
}
