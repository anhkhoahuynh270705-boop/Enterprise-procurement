package com.example.shopping.integration.kafka.outbox.entity;

import java.time.LocalDateTime;
import java.util.UUID;

public record OutboxEvent(
        UUID id,
        String topic,
        String messageKey,
        String eventType,
        String payload,
        int attempts,
        LocalDateTime createdAt) {
}
