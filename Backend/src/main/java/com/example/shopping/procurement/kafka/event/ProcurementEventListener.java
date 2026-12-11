package com.example.shopping.procurement.kafka.event;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import com.example.shopping.integration.kafka.inbox.service.InboxService;
import com.example.shopping.integration.mail.factory.NotificationServiceFactory;
import com.example.shopping.integration.mail.service.NotificationService;
import com.example.shopping.procurement.kafka.model.ProcurementEvent;

import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@FieldDefaults(level = lombok.AccessLevel.PRIVATE, makeFinal = true)
public class ProcurementEventListener {

    NotificationServiceFactory notificationServiceFactory;
    InboxService inboxService;

    public ProcurementEventListener(NotificationServiceFactory notificationServiceFactory, InboxService inboxService) {
        this.notificationServiceFactory = notificationServiceFactory;
        this.inboxService = inboxService;
    }

    public void processProcurementEvent(ProcurementEvent event) {
        log.info("Nhận sự kiện cho phiếu:", event.getEventType(), event.getTicketCode());
        for (NotificationService service : notificationServiceFactory.getAllServices()) {
            try {
                service.sendNotification(event);
            } catch (Exception e) {
                log.error("Lỗi khi xử lý thông báo kênh:", service.getChannel(), e.getMessage());
            }
        }
    }

    @KafkaListener(topics = ProcurementEventPublisher.TOPIC_PROCUREMENT_EVENTS, groupId = "procurement-group", autoStartup = "true")
    public void handleKafkaMessage(ProcurementEvent event,
            @Header(name = "x-outbox-event-id", required = false) byte[] eventIdHeader) {
        log.info("Nhận message từ Kafka:", event);
        inboxService.processOnce("procurement-notifications", eventId(eventIdHeader), () -> processProcurementEvent(event));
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
