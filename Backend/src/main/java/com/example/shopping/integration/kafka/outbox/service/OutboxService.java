package com.example.shopping.integration.kafka.outbox.service;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class OutboxService {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    @Transactional(propagation = Propagation.MANDATORY)
    public UUID enqueue(String topic, String messageKey, String eventType, Object payload) {
        try {
            UUID id = UUID.randomUUID();
            jdbcTemplate.update("""
                    INSERT INTO outbox_events (id, topic, message_key, event_type, payload)
                    VALUES (?, ?, ?, ?, ?)
                    """, id, topic, messageKey, eventType, objectMapper.writeValueAsString(payload));
            return id;
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Không thể serialize Kafka outbox event", exception);
        }
    }
}
