package com.example.shopping.workflow.camunda.event;

import org.springframework.stereotype.Component;

import com.example.shopping.integration.kafka.outbox.service.OutboxService;
import com.example.shopping.workflow.camunda.event.dto.WorkflowReviewEvent;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class WorkflowReviewEventPublisher {

    public static final String TOPIC_WORKFLOW_REVIEW_EVENTS = "workflow-review-events";

    private final OutboxService outboxService;

    public void publish(WorkflowReviewEvent event) {
        outboxService.enqueue(TOPIC_WORKFLOW_REVIEW_EVENTS, event.entityId().toString(), "WORKFLOW_REVIEW", event);
    }
}
