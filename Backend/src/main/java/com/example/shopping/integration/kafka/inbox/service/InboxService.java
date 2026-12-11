package com.example.shopping.integration.kafka.inbox.service;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class InboxService {

    JdbcTemplate jdbcTemplate;
    TransactionTemplate transactionTemplate;

    /** Executes a consumer's database work once per outbox event ID. */
    public void processOnce(String consumerName, UUID eventId, Runnable work) {
        if (eventId == null) {
            work.run();
            return;
        }
        transactionTemplate.executeWithoutResult(status -> {
            int inserted = jdbcTemplate.update("""
                    INSERT INTO processed_outbox_messages (consumer_name, event_id)
                    VALUES (?, ?) ON CONFLICT DO NOTHING
                    """, consumerName, eventId);
            if (inserted == 1) work.run();
        });
    }
}
