package com.procureflow.service;

import com.procureflow.common.BusinessException;
import com.procureflow.common.PageResult;
import com.procureflow.domain.AuditActions;
import com.procureflow.domain.RequestStatus;
import com.procureflow.domain.Roles;
import com.procureflow.domain.TaskStatus;
import com.procureflow.dto.approval.ApprovalDecisionRequest;
import com.procureflow.dto.approval.ApprovalTaskView;
import com.procureflow.dto.request.RequestDetailView;
import com.procureflow.entity.ApprovalRecord;
import com.procureflow.entity.ApprovalTask;
import com.procureflow.entity.PurchaseRequest;
import com.procureflow.mapper.ApprovalRecordMapper;
import com.procureflow.mapper.ApprovalTaskMapper;
import com.procureflow.mapper.PurchaseRequestMapper;
import com.procureflow.security.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class ApprovalService {

    private final ApprovalTaskMapper taskMapper;
    private final ApprovalRecordMapper recordMapper;
    private final PurchaseRequestMapper requestMapper;
    private final RequestService requestService;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public PageResult<ApprovalTaskView> todo(AuthUser user, String keyword, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        List<String> roles = approverRoles(user);
        String kw = StringUtils.hasText(keyword) ? keyword.trim() : null;
        List<ApprovalTaskView> items = taskMapper.findTodo(user.getId(), roles, kw, (safePage - 1) * safeSize, safeSize);
        long total = taskMapper.countTodo(user.getId(), roles, kw);
        return PageResult.of(items, total, safePage, safeSize);
    }

    @Transactional(readOnly = true)
    public PageResult<ApprovalTaskView> history(AuthUser user, String keyword, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String kw = StringUtils.hasText(keyword) ? keyword.trim() : null;
        List<ApprovalTaskView> items = taskMapper.findHistory(user.getId(), kw, (safePage - 1) * safeSize, safeSize);
        long total = taskMapper.countHistory(user.getId(), kw);
        return PageResult.of(items, total, safePage, safeSize);
    }

    public long todoCount(AuthUser user) {
        if (approverRoles(user).isEmpty()) {
            return 0;
        }
        return taskMapper.countTodo(user.getId(), approverRoles(user), null);
    }

    public long historyCount(AuthUser user) {
        return taskMapper.countHistory(user.getId(), null);
    }

    @Transactional
    public RequestDetailView decide(Long taskId, ApprovalDecisionRequest body, AuthUser user) {
        if (!user.hasPermission(Roles.PERM_REQUEST_APPROVE)) {
            throw BusinessException.forbidden("当前账号没有审批权限");
        }
        String action = body.action() == null ? "" : body.action().trim().toUpperCase();
        if (!List.of("APPROVE", "REJECT", "RETURN").contains(action)) {
            throw BusinessException.badRequest("不支持的审批动作");
        }
        String comment = body.comment() == null ? "" : body.comment().trim();
        if (("REJECT".equals(action) || "RETURN".equals(action)) && !StringUtils.hasText(comment)) {
            throw BusinessException.badRequest(("REJECT".equals(action) ? "驳回" : "退回") + "申请时必须填写审批意见");
        }
        if (comment.length() > 1000) {
            throw BusinessException.badRequest("审批意见不能超过 1000 个字符");
        }
        ApprovalTask task = taskMapper.findById(taskId);
        if (task == null) {
            throw BusinessException.notFound("审批任务不存在");
        }
        PurchaseRequest request = requestMapper.findById(task.getRequestId());
        if (request == null) {
            throw BusinessException.notFound("对应的采购申请不存在");
        }
        if (RequestStatus.PENDING_APPROVAL.name().equals(request.getStatus())
                && TaskStatus.PENDING.equals(task.getStatus())
                && Objects.equals(task.getRoundNo(), request.getSubmissionRound())
                && Objects.equals(task.getNodeOrder(), request.getCurrentNodeOrder())) {
            if (!requestService.canActOnCurrentTask(request, user, task)) {
                throw BusinessException.forbidden("您不是当前审批节点的有权审批人");
            }
        } else {
            throw BusinessException.conflict("该审批任务已处理或流程已发生变化，请刷新待办列表");
        }
        if (body.version() == null || !body.version().equals(request.getVersion())) {
            throw BusinessException.conflict("申请单状态已发生变化，请刷新后重试");
        }
        List<ApprovalTask> allTasks = taskMapper.findByRequestId(request.getId());
        ApprovalTask nextTask = allTasks.stream()
                .filter(t -> Objects.equals(t.getRoundNo(), request.getSubmissionRound())
                        && t.getNodeOrder() > task.getNodeOrder()
                        && TaskStatus.PENDING.equals(t.getStatus()))
                .min(java.util.Comparator.comparing(ApprovalTask::getNodeOrder))
                .orElse(null);
        String newTaskStatus;
        String newRequestStatus;
        Integer nextNodeOrder;
        LocalDateTime approvedAt;
        LocalDateTime now = LocalDateTime.now();
        String auditAction;
        String auditDetail;
        switch (action) {
            case "APPROVE" -> {
                newTaskStatus = TaskStatus.APPROVED;
                if (nextTask != null) {
                    newRequestStatus = RequestStatus.PENDING_APPROVAL.name();
                    nextNodeOrder = nextTask.getNodeOrder();
                    approvedAt = null;
                    auditAction = AuditActions.APPROVAL_APPROVED;
                    auditDetail = "同意第 " + task.getRoundNo() + " 轮「" + task.getNodeName() + "」节点审批，流转至下一节点「"
                            + nextTask.getNodeName() + "」" + commentSuffix(comment);
                } else {
                    newRequestStatus = RequestStatus.APPROVED.name();
                    nextNodeOrder = null;
                    approvedAt = now;
                    auditAction = AuditActions.APPROVAL_APPROVED;
                    auditDetail = "同意第 " + task.getRoundNo() + " 轮「" + task.getNodeName() + "」节点审批，审批流程全部通过"
                            + commentSuffix(comment);
                }
            }
            case "REJECT" -> {
                newTaskStatus = TaskStatus.REJECTED;
                newRequestStatus = RequestStatus.REJECTED.name();
                nextNodeOrder = null;
                approvedAt = null;
                auditAction = AuditActions.APPROVAL_REJECTED;
                auditDetail = "驳回第 " + task.getRoundNo() + " 轮「" + task.getNodeName() + "」节点审批，流程终止；意见：" + comment;
            }
            case "RETURN" -> {
                newTaskStatus = TaskStatus.RETURNED;
                newRequestStatus = RequestStatus.RETURNED.name();
                nextNodeOrder = null;
                approvedAt = null;
                auditAction = AuditActions.APPROVAL_RETURNED;
                auditDetail = "退回第 " + task.getRoundNo() + " 轮「" + task.getNodeName() + "」节点审批至申请人修改；意见：" + comment;
            }
            default -> throw new IllegalStateException("unreachable");
        }
        int taskUpdated = taskMapper.markProcessed(task.getId(), newTaskStatus, comment.isEmpty() ? null : comment,
                user.getId(), now);
        if (taskUpdated != 1) {
            throw BusinessException.conflict("该审批任务已被处理，请刷新后重试");
        }
        int requestUpdated = requestMapper.advanceApproval(request.getId(), newRequestStatus, nextNodeOrder,
                approvedAt, now, body.version());
        if (requestUpdated != 1) {
            throw BusinessException.conflict("申请单状态已发生变化，请刷新后重试");
        }
        if (!"APPROVE".equals(action) || nextTask == null) {
            taskMapper.cancelPending(request.getId(), request.getSubmissionRound(), now);
        }
        ApprovalRecord record = new ApprovalRecord();
        record.setRequestId(request.getId());
        record.setTaskId(task.getId());
        record.setRoundNo(task.getRoundNo());
        record.setNodeOrder(task.getNodeOrder());
        record.setNodeName(task.getNodeName());
        record.setActorId(user.getId());
        record.setActorName(user.getDisplayName());
        record.setActorRole(task.getRequiredRole());
        record.setAction(action);
        record.setComment(comment.isEmpty() ? null : comment);
        record.setCreatedAt(now);
        recordMapper.insert(record);
        auditService.record(request.getId(), "PURCHASE_REQUEST", request.getId(), auditAction, user, auditDetail);
        return requestService.getDetail(request.getId(), user);
    }

    private String commentSuffix(String comment) {
        return StringUtils.hasText(comment) ? "；意见：" + comment : "";
    }

    private List<String> approverRoles(AuthUser user) {
        return user.getRoles().stream().filter(Roles::isApproverRole).toList();
    }
}
