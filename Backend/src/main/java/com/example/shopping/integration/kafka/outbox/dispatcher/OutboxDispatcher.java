package com.example.shopping.integration.kafka.outbox.dispatcher;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.example.shopping.integration.kafka.outbox.entity.OutboxEvent;
import com.example.shopping.procurement.kafka.model.ProcurementEvent;
import com.example.shopping.requestForQuotation.kafka.event.RfqApprovedKafkaEvent;
import com.example.shopping.workflow.camunda.event.dto.WorkflowReviewEvent;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxDispatcher {

    private static final int BATCH_SIZE = 10;
    private static final int MAX_ATTEMPTS = 12;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Scheduled(fixedDelayString = "${outbox.dispatch-delay-ms:1000}")
    public void dispatch() {
        List<OutboxEvent> batch = transactionTemplate.execute(status -> claimBatch());
        if (batch == null) return;
        for (OutboxEvent event : batch) dispatchOne(event);
    }

    private List<OutboxEvent> claimBatch() {
        List<OutboxEvent> events = jdbcTemplate.query("""
                SELECT id, topic, message_key, event_type, payload, attempts, created_at
                FROM outbox_events
                WHERE (status = 'PENDING' AND next_attempt_at <= CURRENT_TIMESTAMP)
                   OR (status = 'PROCESSING' AND locked_until <= CURRENT_TIMESTAMP)
                ORDER BY created_at
                LIMIT ?
                FOR UPDATE SKIP LOCKED
                """, (rs, rowNum) -> new OutboxEvent(
                rs.getObject("id", UUID.class), rs.getString("topic"), rs.getString("message_key"),
                rs.getString("event_type"), rs.getString("payload"), rs.getInt("attempts"),
                rs.getTimestamp("created_at").toLocalDateTime()), BATCH_SIZE);
        for (OutboxEvent event : events) {
            jdbcTemplate.update("""
                    UPDATE outbox_events
                    SET status = 'PROCESSING', attempts = attempts + 1,
                        locked_until = CURRENT_TIMESTAMP + INTERVAL '2 minutes'
                    WHERE id = ?
                    """, event.id());
        }
        return events;
    }

    private void dispatchOne(OutboxEvent event) {
        try {
            Object payload = deserialize(event);
            ProducerRecord<String, Object> record = new ProducerRecord<>(event.topic(), event.messageKey(), payload);
            record.headers().add(new RecordHeader("x-outbox-event-id", event.id().toString().getBytes(StandardCharsets.UTF_8)));
            kafkaTemplate.send(record).get(10, TimeUnit.SECONDS);
            jdbcTemplate.update("""
                    UPDATE outbox_events
                    SET status = 'SENT', sent_at = CURRENT_TIMESTAMP, locked_until = NULL, last_error = NULL
                    WHERE id = ?
                    """, event.id());
        } catch (Exception exception) {
            int attempts = event.attempts() + 1;
            boolean dead = attempts >= MAX_ATTEMPTS;
            long delaySeconds = Math.min(3600, 1L << Math.min(attempts, 12));
            LocalDateTime retryAt = LocalDateTime.now().plusSeconds(delaySeconds);
            jdbcTemplate.update("""
                    UPDATE outbox_events
                    SET status = ?, next_attempt_at = ?, locked_until = NULL, last_error = ?
                    WHERE id = ?
                    """, dead ? "DEAD" : "PENDING", retryAt,
                    abbreviate(exception.toString(), 4000), event.id());
            log.error("Outbox event {} {} failed; status={}", event.id(), event.eventType(), dead ? "DEAD" : "PENDING", exception);
        }
    }

    private Object deserialize(OutboxEvent event) throws Exception {
        return switch (event.eventType()) {
            case "PROCUREMENT" -> objectMapper.readValue(event.payload(), ProcurementEvent.class);
            case "WORKFLOW_REVIEW" -> objectMapper.readValue(event.payload(), WorkflowReviewEvent.class);
            case "RFQ_APPROVED" -> objectMapper.readValue(event.payload(), RfqApprovedKafkaEvent.class);
            default -> throw new IllegalArgumentException("Unsupported outbox event type: " + event.eventType());
        };
    }

    private String abbreviate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
