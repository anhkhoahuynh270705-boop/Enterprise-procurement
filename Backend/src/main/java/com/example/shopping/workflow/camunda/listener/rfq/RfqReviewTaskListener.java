package com.example.shopping.workflow.camunda.listener.rfq;

import org.camunda.bpm.engine.delegate.DelegateTask;
import org.camunda.bpm.engine.delegate.TaskListener;
import org.springframework.stereotype.Component;

import com.example.shopping.requestForQuotation.enums.RfqReviewDecision;

@Component("rfqReviewTaskListener")
public class RfqReviewTaskListener implements TaskListener {

    @Override
    public void notify(DelegateTask task) {
        Object rawDecision = task.getVariable("decision");
        RfqReviewDecision decision;
        try {
            decision = RfqReviewDecision.valueOf(rawDecision == null ? "" : rawDecision.toString());
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Vui lòng chọn quyết định duyệt RFQ hợp lệ.", exception);
        }

        String reason = task.getVariable("reviewReason") == null
                ? "" : task.getVariable("reviewReason").toString().trim();
        if (reason.length() < 10 || reason.length() > 2000) {
            throw new IllegalArgumentException("Nhận xét RFQ phải có từ 10 đến 2000 ký tự.");
        }

        Object rawReviewer = task.getVariable("reviewedBy");
        String reviewer = rawReviewer == null ? "" : rawReviewer.toString().trim();
        if (reviewer.isBlank()) reviewer = task.getAssignee();
        if (reviewer == null || reviewer.isBlank()) {
            throw new IllegalArgumentException("Không xác định được Checker đã xử lý RFQ.");
        }

        task.setVariable("decision", decision.name());
        task.setVariable("reviewReason", reason);
        task.setVariable("reviewedBy", reviewer);
    }
}
