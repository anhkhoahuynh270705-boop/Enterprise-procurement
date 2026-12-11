package com.example.shopping.requestForQuotation.kafka.publisher;

import com.example.shopping.integration.kafka.outbox.service.OutboxService;
import com.example.shopping.requestForQuotation.kafka.event.RfqApprovedKafkaEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class RfqEventPublisher {

    public static final String TOPIC_RFQ_APPROVED = "rfq-approved-events";

    private final OutboxService outboxService;

    @Transactional
    public void publishRfqApproved(RfqApprovedKafkaEvent event) {
        outboxService.enqueue(TOPIC_RFQ_APPROVED, event.rfqId().toString(), "RFQ_APPROVED", event);
    }
}
