package com.example.shopping.workflow.camunda.delegate.rfq;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.camunda.bpm.engine.delegate.JavaDelegate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.example.shopping.common.enums.ErrorEnum;
import com.example.shopping.requestForQuotation.entity.Rfq;
import com.example.shopping.requestForQuotation.entity.RfqAuditLog;
import com.example.shopping.requestForQuotation.entity.RfqItemAward;
import com.example.shopping.requestForQuotation.entity.RfqQuoteRound;
import com.example.shopping.requestForQuotation.enums.RfqReviewDecision;
import com.example.shopping.requestForQuotation.enums.RfqStatus;
import com.example.shopping.requestForQuotation.kafka.event.RfqApprovedKafkaEvent;
import com.example.shopping.requestForQuotation.kafka.publisher.RfqEventPublisher;
import com.example.shopping.requestForQuotation.repository.RfqAuditLogRepository;
import com.example.shopping.requestForQuotation.repository.RfqRepository;
import com.example.shopping.requestForQuotation.service.RfqSelectionEmailService;
import com.example.shopping.supplier.entity.SupplierEntity;
import com.example.shopping.workflow.camunda.event.WorkflowReviewEventPublisher;
import com.example.shopping.workflow.camunda.event.dto.WorkflowReviewEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component("rfqReviewOutcomeDelegate")
@RequiredArgsConstructor
public class RfqReviewOutcomeDelegate implements JavaDelegate {

    private final RfqRepository rfqRepository;
    private final RfqAuditLogRepository auditLogRepository;
    private final RfqEventPublisher rfqEventPublisher;
    private final WorkflowReviewEventPublisher reviewEventPublisher;
    private final RfqSelectionEmailService selectionEmailService;

    @Override
    @Transactional
    public void execute(DelegateExecution execution) {
        UUID rfqId = parseUuid(execution.getVariable("rfqId"));
        String stage = requiredText(execution.getVariable("reviewStage"), "Thiếu reviewStage trong Camunda.");
        RfqReviewDecision decision = parseDecision(execution.getVariable("decision"));
        String reviewer = requiredText(execution.getVariable("reviewedBy"), "Thiếu người duyệt RFQ.");
        String reason = requiredText(execution.getVariable("reviewReason"), "Thiếu lý do duyệt RFQ.");

        Rfq rfq = rfqRepository.findById(rfqId).orElseThrow(() -> ErrorEnum.RFQ_NOT_FOUND.ex());
        boolean initial = "INITIAL".equals(stage);
        if (!initial && !"RESULT".equals(stage)) {
            throw ErrorEnum.RFQ_CANNOT_REVIEW.ex("Giai đoạn duyệt RFQ không hợp lệ.");
        }
        RfqStatus expected = initial ? RfqStatus.PENDING_RFQ_APPROVAL : RfqStatus.PENDING_RESULT_APPROVAL;
        if (rfq.getStatus() != expected) {
            throw ErrorEnum.RFQ_CANNOT_REVIEW.ex("Trạng thái RFQ không khớp với quy trình Camunda.");
        }
        if (rfq.getCreatedBy().equals(reviewer)) {
            throw ErrorEnum.RFQ_SELF_REVIEW.ex();
        }

        LocalDateTime now = LocalDateTime.now();
        RfqStatus outcome = resultStatus(initial, decision);
        rfq.setStatus(outcome);
        rfq.setReviewedBy(reviewer);
        rfq.setReviewedAt(now);
        rfq.setReviewReason(reason);
        rfq.setUpdatedAt(now);
        rfqRepository.save(rfq);

        String action = (initial ? "INITIAL" : "RESULT") + "_REVIEW_" + decision.name();
        auditLogRepository.save(new RfqAuditLog(rfq, reviewer, action,
                Map.of("decision", decision.name(), "reason", reason, "status", outcome.name()), now));

        if (initial && decision == RfqReviewDecision.APPROVE) {
            rfqEventPublisher.publishRfqApproved(new RfqApprovedKafkaEvent(rfq.getId(), reviewer, now));
        }
        reviewEventPublisher.publish(new WorkflowReviewEvent(
                "RFQ", rfq.getId(), rfq.getRfqCode(), rfq.getTitle(), rfq.getCreatedBy(),
                reviewer, outcome.name(), reason, rfq.getEstimatedValue(), now));

        if (!initial && decision == RfqReviewDecision.APPROVE) {
            notifySuppliersOfSelection(rfq);
        }

        log.info("RFQ {} {} review completed with status {}", rfq.getRfqCode(), stage, outcome);
    }

    private RfqStatus resultStatus(boolean initial, RfqReviewDecision decision) {
        return switch (decision) {
            case APPROVE ->
                initial ? RfqStatus.SENT : RfqStatus.SELECTED_SUPPLIER;
            case RETURN ->
                initial ? RfqStatus.RETURNED : RfqStatus.COMPARING;
            case REJECT ->
                RfqStatus.REJECTED;
        };
    }

    private UUID parseUuid(Object value) {
        try {
            return UUID.fromString(requiredText(value, "Thiếu rfqId trong."));
        } catch (IllegalArgumentException exception) {
            throw ErrorEnum.RFQ_CANNOT_REVIEW.ex("rfqId trong Camunda không hợp lệ.");
        }
    }

    private RfqReviewDecision parseDecision(Object value) {
        try {
            return RfqReviewDecision.valueOf(requiredText(value, "Thiếu quyết định duyệt RFQ."));
        } catch (IllegalArgumentException exception) {
            throw ErrorEnum.RFQ_CANNOT_REVIEW.ex("Quyết định duyệt RFQ không hợp lệ.");
        }
    }

    private String requiredText(Object value, String message) {
        if (value == null || value.toString().isBlank()) {
            throw ErrorEnum.RFQ_CANNOT_REVIEW.ex(message);
        }
        return value.toString().trim();
    }

    /**
     * Sends accept emails to selected suppliers and reject emails.
     */
    private void notifySuppliersOfSelection(Rfq rfq) {
        Set<UUID> selectedSupplierIds = new HashSet<>();
        if (rfq.getSelectedSupplier() != null) {
            selectedSupplierIds.add(rfq.getSelectedSupplier().getId());
        }
        for (RfqItemAward award : rfq.getItemAwards()) {
            selectedSupplierIds.add(award.getSupplier().getId());
        }

        Set<UUID> notified = new HashSet<>();
        for (SupplierEntity supplier : rfq.getQuoteRounds().stream()
                .map(RfqQuoteRound::getSupplier)
                .collect(Collectors.toList())) {
            if (!notified.add(supplier.getId())) {
                continue;
            }
            if (supplier.getEmail() == null || supplier.getEmail().isBlank()) {
                continue;
            }

            boolean accepted = selectedSupplierIds.contains(supplier.getId());
            try {
                if (accepted) {
                    selectionEmailService.sendSelectionAccepted(
                            supplier.getEmail(), supplier.getName(), rfq.getRfqCode(), rfq.getTitle());
                } else {
                    selectionEmailService.sendSelectionRejected(
                            supplier.getEmail(), supplier.getName(), rfq.getRfqCode(), rfq.getTitle());
                }
            } catch (Exception e) {
                log.error("Không gửi được email kết quả lựa chọn RFQ {} tới NCC {} ({})",
                        rfq.getRfqCode(), supplier.getName(), supplier.getEmail(), e);
            }
        }
    }
}
