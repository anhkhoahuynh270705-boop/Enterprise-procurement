package com.example.shopping.workflow.camunda.service;

import java.util.HashMap;
import java.util.Map;

import org.camunda.bpm.engine.RuntimeService;
import org.camunda.bpm.engine.TaskService;
import org.camunda.bpm.engine.runtime.ProcessInstance;
import org.camunda.bpm.engine.task.Task;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.shopping.common.enums.ErrorEnum;
import com.example.shopping.requestForQuotation.dto.request.RfqDecisionRequest;
import com.example.shopping.requestForQuotation.entity.Rfq;
import com.example.shopping.requestForQuotation.enums.RfqStatus;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class RfqWorkflowService {

    public static final String INITIAL_PROCESS_KEY = "rfq-initial-approval";
    public static final String RESULT_PROCESS_KEY = "rfq-result-approval";

    private static final String INITIAL_TASK_KEY = "UserTask_RfqInitialReview";
    private static final String RESULT_TASK_KEY = "UserTask_RfqResultReview";

    RuntimeService runtimeService;
    TaskService taskService;

    @Transactional
    public String startInitialReview(Rfq rfq) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("rfqId", rfq.getId().toString());
        variables.put("rfqCode", rfq.getRfqCode());
        variables.put("submittedBy", rfq.getCreatedBy());
        variables.put("reviewStage", "INITIAL");

        ProcessInstance instance = runtimeService.startProcessInstanceByKey(
                INITIAL_PROCESS_KEY, rfq.getRfqCode(), variables);
        rfq.setInitialProcessInstanceId(instance.getId());
        return instance.getId();
    }

    @Transactional
    public String startResultReview(Rfq rfq) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("rfqId", rfq.getId().toString());
        variables.put("rfqCode", rfq.getRfqCode());
        variables.put("submittedBy", rfq.getCreatedBy());
        variables.put("reviewStage", "RESULT");

        ProcessInstance instance = runtimeService.startProcessInstanceByKey(
                RESULT_PROCESS_KEY, rfq.getRfqCode() + ":result", variables);
        rfq.setResultProcessInstanceId(instance.getId());
        return instance.getId();
    }

    @Transactional
    public void completeReview(Rfq rfq, RfqDecisionRequest request, String reviewer) {
        boolean initialReview = rfq.getStatus() == RfqStatus.PENDING_RFQ_APPROVAL;
        String processInstanceId = initialReview
                ? rfq.getInitialProcessInstanceId()
                : rfq.getResultProcessInstanceId();
        String taskDefinitionKey = initialReview ? INITIAL_TASK_KEY : RESULT_TASK_KEY;

        if (processInstanceId == null || processInstanceId.isBlank()) {
            throw ErrorEnum.RFQ_CANNOT_REVIEW.ex("Không tìm thấy quy trình đang chạy cho RFQ.");
        }

        Task task = taskService.createTaskQuery()
                .processInstanceId(processInstanceId)
                .taskDefinitionKey(taskDefinitionKey)
                .active()
                .singleResult();
        if (task == null) {
            throw ErrorEnum.RFQ_CANNOT_REVIEW.ex("Không tìm thấy task duyệt RFQ đang hoạt động.");
        }

        Map<String, Object> variables = new HashMap<>();
        variables.put("decision", request.decision().name());
        variables.put("reviewReason", request.reason().trim());
        variables.put("reviewedBy", reviewer);
        taskService.complete(task.getId(), variables);
    }

    @Transactional
    public void cancelActiveReviews(Rfq rfq, String reason) {
        cancelIfActive(rfq.getInitialProcessInstanceId(), reason);
        cancelIfActive(rfq.getResultProcessInstanceId(), reason);
    }

    private void cancelIfActive(String processInstanceId, String reason) {
        if (processInstanceId == null || processInstanceId.isBlank()) return;
        ProcessInstance active = runtimeService.createProcessInstanceQuery()
                .processInstanceId(processInstanceId)
                .active()
                .singleResult();
        if (active != null) runtimeService.deleteProcessInstance(processInstanceId, reason);
    }
}
