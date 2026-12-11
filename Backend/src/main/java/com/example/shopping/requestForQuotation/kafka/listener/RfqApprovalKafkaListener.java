package com.example.shopping.requestForQuotation.kafka.listener;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import com.example.shopping.integration.kafka.inbox.service.InboxService;
import com.example.shopping.requestForQuotation.kafka.event.RfqApprovedKafkaEvent;
import com.example.shopping.requestForQuotation.kafka.publisher.RfqEventPublisher;
import com.example.shopping.requestForQuotation.service.SupplierInvitationService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class RfqApprovalKafkaListener {

    private final SupplierInvitationService invitationService;
    private final InboxService inboxService;

    @KafkaListener(
            topics = RfqEventPublisher.TOPIC_RFQ_APPROVED,
            groupId = "rfq-invitation-group")
    public void sendSupplierInvitations(RfqApprovedKafkaEvent event,
            @Header(name = "x-outbox-event-id", required = false) byte[] eventIdHeader) {
        log.info("Nhận sự kiện RFQ đã duyệt từ Kafka:",
                event.rfqId(), event.approvedBy());
        inboxService.processOnce("rfq-supplier-invitations", eventId(eventIdHeader),
                () -> invitationService.sendInvitationsForApprovedRfq(event.rfqId(), event.approvedBy()));
    }

    private UUID eventId(byte[] eventIdHeader) {
        if (eventIdHeader == null) return null;
        try {
            return UUID.fromString(new String(eventIdHeader, StandardCharsets.UTF_8));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
