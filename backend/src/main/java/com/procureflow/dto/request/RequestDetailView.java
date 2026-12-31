package com.procureflow.dto.request;

import com.procureflow.dto.rule.RuleSnapshot;
import com.procureflow.entity.ApprovalRecord;
import com.procureflow.entity.ApprovalTask;
import com.procureflow.entity.AuditLog;
import com.procureflow.entity.PaymentOrder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class RequestDetailView {
    private Long id;
    private String requestNo;
    private String title;
    private String purpose;
    private Long departmentId;
    private String departmentName;
    private Long applicantId;
    private String applicantName;
    private String applicantUsername;
    private BigDecimal totalAmount;
    private String currency;
    private String status;
    private Integer currentNodeOrder;
    private String currentNodeName;
    private String currentApproverRole;
    private Long ruleId;
    private Integer ruleVersion;
    private RuleSnapshot ruleSnapshot;
    private Integer submissionRound;
    private Integer version;
    private String payeeName;
    private String payeeBank;
    private String payeeAccount;
    private LocalDateTime submittedAt;
    private LocalDateTime approvedAt;
    private LocalDateTime paidAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<RequestItemView> items;
    private List<ApprovalTask> tasks;
    private List<ApprovalRecord> approvalRecords;
    private List<AuditLog> timeline;
    private PaymentOrder payment;
    private List<String> allowedActions;
}
