package com.example.shopping.procurement.kafka.event;

import org.springframework.stereotype.Component;

import com.example.shopping.integration.kafka.outbox.service.OutboxService;
import com.example.shopping.procurement.kafka.model.ProcurementEvent;

import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Component
@RequiredArgsConstructor
@FieldDefaults (level = lombok.AccessLevel.PRIVATE, makeFinal = true)
public class ProcurementEventPublisher {

    public static final String TOPIC_PROCUREMENT_EVENTS = "procurement-events";

    private final OutboxService outboxService;

    public void publishEvent(ProcurementEvent event) {
        outboxService.enqueue(TOPIC_PROCUREMENT_EVENTS, event.getTicketCode(), "PROCUREMENT", event);
    }
}
