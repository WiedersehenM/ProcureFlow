package com.procureflow.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procureflow.common.BusinessException;
import com.procureflow.common.PageResult;
import com.procureflow.domain.AuditActions;
import com.procureflow.domain.PaymentStatus;
import com.procureflow.domain.RequestStatus;
import com.procureflow.domain.Roles;
import com.procureflow.domain.TaskStatus;
import com.procureflow.dto.request.RequestDetailView;
import com.procureflow.dto.request.RequestItemInput;
import com.procureflow.dto.request.RequestItemView;
import com.procureflow.dto.request.RequestSaveRequest;
import com.procureflow.dto.request.RequestSummaryView;
import com.procureflow.dto.request.VersionRequest;
import com.procureflow.dto.rule.RuleSnapshot;
import com.procureflow.entity.ApprovalRecord;
import com.procureflow.entity.ApprovalRuleNode;
import com.procureflow.entity.ApprovalTask;
import com.procureflow.entity.Department;
import com.procureflow.entity.PaymentOrder;
import com.procureflow.entity.PurchaseRequest;
import com.procureflow.entity.PurchaseRequestItem;
import com.procureflow.entity.User;
import com.procureflow.mapper.ApprovalRecordMapper;
import com.procureflow.mapper.ApprovalTaskMapper;
import com.procureflow.mapper.AuditLogMapper;
import com.procureflow.mapper.DepartmentMapper;
import com.procureflow.mapper.PaymentOrderMapper;
import com.procureflow.mapper.PurchaseRequestItemMapper;
import com.procureflow.mapper.PurchaseRequestMapper;
import com.procureflow.mapper.RoleMapper;
import com.procureflow.mapper.UserMapper;
import com.procureflow.security.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RequestService {

    private final PurchaseRequestMapper requestMapper;
    private final PurchaseRequestItemMapper itemMapper;
    private final DepartmentMapper departmentMapper;
    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final ApprovalRuleService ruleService;
    private final ApprovalTaskMapper taskMapper;
    private final ApprovalRecordMapper recordMapper;
    private final AuditLogMapper auditLogMapper;
    private final PaymentOrderMapper paymentOrderMapper;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public PageResult<RequestSummaryView> listMine(AuthUser user, String status, String keyword,
                                                   LocalDate dateFrom, LocalDate dateTo, int page, int size) {
        String normalizedStatus = normalizeStatus(status);
        String normalizedKeyword = normalizeKeyword(keyword);
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        LocalDateTime from = dateFrom == null ? null : dateFrom.atStartOfDay();
        LocalDateTime to = dateTo == null ? null : dateTo.plusDays(1).atStartOfDay();
        List<RequestSummaryView> items = requestMapper.searchMine(user.getId(), normalizedStatus, normalizedKeyword,
                from, to, (safePage - 1) * safeSize, safeSize);
        long total = requestMapper.countMine(user.getId(), normalizedStatus, normalizedKeyword, from, to);
        return PageResult.of(items, total, safePage, safeSize);
    }

    @Transactional
    public RequestDetailView create(RequestSaveRequest requestBody, AuthUser user) {
        requirePermission(user, Roles.PERM_REQUEST_CREATE, "当前账号没有发起采购申请的权限");
        if (user.getDepartmentId() == null || departmentMapper.findById(user.getDepartmentId()) == null) {
            throw BusinessException.badRequest("当前账号未归属有效部门，无法发起采购申请");
        }
        CalculatedContent content = calculate(requestBody);
        LocalDateTime now = LocalDateTime.now();
        PurchaseRequest request = new PurchaseRequest();
        request.setRequestNo("TMP-" + UUID.randomUUID().toString().replace("-", "").substring(0, 24));
        request.setTitle(content.title());
        request.setPurpose(content.purpose());
        request.setDepartmentId(user.getDepartmentId());
        request.setApplicantId(user.getId());
        request.setTotalAmount(content.totalAmount());
        request.setCurrency("CNY");
        request.setStatus(RequestStatus.DRAFT.name());
        request.setCurrentNodeOrder(null);
        request.setSubmissionRound(0);
        request.setVersion(0);
        request.setPayeeName(content.payeeName());
        request.setPayeeBank(content.payeeBank());
        request.setPayeeAccount(content.payeeAccount());
        request.setCreatedAt(now);
        request.setUpdatedAt(now);
        requestMapper.insert(request);
        String requestNo = "PR" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
                + String.format("%06d", request.getId());
        requestMapper.updateRequestNo(request.getId(), requestNo);
        insertItems(request.getId(), content.items(), now);
        auditService.record(request.getId(), "PURCHASE_REQUEST", request.getId(), AuditActions.REQUEST_CREATED, user,
                "创建采购申请草稿「" + content.title() + "」，预估合计 ¥" + content.totalAmount().toPlainString());
        return getDetail(request.getId(), user);
    }

    @Transactional
    public RequestDetailView update(Long id, RequestSaveRequest requestBody, AuthUser user) {
        PurchaseRequest request = requireRequest(id);
        requireOwner(request, user);
        if (!RequestStatus.EDITABLE.contains(request.getStatus())) {
            throw BusinessException.conflict("当前状态不允许编辑，仅草稿或已退回的申请可以修改");
        }
        if (requestBody.version() == null) {
            throw BusinessException.badRequest("缺少版本号");
        }
        if (!requestBody.version().equals(request.getVersion())) {
            throw BusinessException.conflict("申请单已被更新，请刷新后重试");
        }
        CalculatedContent content = calculate(requestBody);
        LocalDateTime now = LocalDateTime.now();
        request.setTitle(content.title());
        request.setPurpose(content.purpose());
        request.setTotalAmount(content.totalAmount());
        request.setPayeeName(content.payeeName());
        request.setPayeeBank(content.payeeBank());
        request.setPayeeAccount(content.payeeAccount());
        request.setUpdatedAt(now);
        int updated = requestMapper.updateContent(request);
        if (updated != 1) {
            throw BusinessException.conflict("申请单已被更新，请刷新后重试");
        }
        itemMapper.deleteByRequestId(id);
        insertItems(id, content.items(), now);
        auditService.record(id, "PURCHASE_REQUEST", id, AuditActions.REQUEST_UPDATED, user,
                "更新采购申请内容「" + content.title() + "」，预估合计 ¥" + content.totalAmount().toPlainString());
        return getDetail(id, user);
    }

    @Transactional
    public RequestDetailView submit(Long id, VersionRequest body, AuthUser user) {
        PurchaseRequest request = requireRequest(id);
        requireOwner(request, user);
        if (!RequestStatus.EDITABLE.contains(request.getStatus())) {
            throw BusinessException.conflict("当前状态不允许提交，仅草稿或已退回的申请可以提交");
        }
        checkVersion(request.getVersion(), body.version());
        validateForSubmit(request);
        ApprovalRuleService.MatchedRule matched = ruleService.match(request.getDepartmentId(), request.getTotalAmount());
        List<ApprovalRuleNode> nodes = matched.nodes();
        if (nodes.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "命中的审批规则未配置审批节点");
        }
        RuleSnapshot snapshot = new RuleSnapshot(matched.rule().getId(), matched.rule().getName(),
                matched.rule().getVersion(), nodes.stream()
                .sorted(Comparator.comparing(ApprovalRuleNode::getNodeOrder))
                .map(n -> new RuleSnapshot.NodeSnapshot(n.getNodeOrder(), n.getNodeName(), n.getApproverRole()))
                .toList());
        String snapshotJson;
        try {
            snapshotJson = objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("无法序列化审批规则快照", e);
        }
        Department department = departmentMapper.findById(request.getDepartmentId());
        Long managerId = resolveManagerForNodes(department, nodes);
        boolean resubmission = RequestStatus.RETURNED.name().equals(request.getStatus());
        int newRound = resubmission ? request.getSubmissionRound() + 1 : 1;
        LocalDateTime now = LocalDateTime.now();
        int firstOrder = nodes.stream().mapToInt(ApprovalRuleNode::getNodeOrder).min().orElse(1);
        int updated = requestMapper.submit(id, request.getTitle(), request.getPurpose(), request.getTotalAmount(),
                RequestStatus.PENDING_APPROVAL.name(), firstOrder, matched.rule().getId(), matched.rule().getVersion(),
                snapshotJson, newRound, now, now, request.getStatus(), request.getVersion());
        if (updated != 1) {
            throw BusinessException.conflict("申请单已被更新或已提交，请刷新后重试");
        }
        for (ApprovalRuleNode node : nodes.stream().sorted(Comparator.comparing(ApprovalRuleNode::getNodeOrder)).toList()) {
            ApprovalTask task = new ApprovalTask();
            task.setRequestId(id);
            task.setRoundNo(newRound);
            task.setNodeOrder(node.getNodeOrder());
            task.setNodeName(node.getNodeName());
            task.setRequiredRole(node.getApproverRole());
            task.setAssigneeId(Roles.DEPT_MANAGER.equals(node.getApproverRole()) ? managerId : null);
            task.setStatus(TaskStatus.PENDING);
            task.setCreatedAt(now);
            task.setUpdatedAt(now);
            taskMapper.insert(task);
        }
        String action = resubmission ? AuditActions.REQUEST_RESUBMITTED : AuditActions.REQUEST_SUBMITTED;
        auditService.record(id, "PURCHASE_REQUEST", id, action, user,
                String.format("第 %d 轮提交「%s」，金额 ¥%s，命中规则「%s」v%d，首个审批节点：%s",
                        newRound, request.getTitle(), request.getTotalAmount().toPlainString(),
                        matched.rule().getName(), matched.rule().getVersion(), nodes.get(0).getNodeName()));
        return getDetail(id, user);
    }

    @Transactional
    public RequestDetailView withdraw(Long id, VersionRequest body, AuthUser user) {
        PurchaseRequest request = requireRequest(id);
        requireOwner(request, user);
        if (!RequestStatus.PENDING_APPROVAL.name().equals(request.getStatus())) {
            throw BusinessException.conflict("仅审批中的申请可以撤回");
        }
        checkVersion(request.getVersion(), body.version());
        LocalDateTime now = LocalDateTime.now();
        int updated = requestMapper.withdraw(id, request.getVersion(), now);
        if (updated != 1) {
            throw BusinessException.conflict("申请单状态已发生变化，请刷新后重试");
        }
        taskMapper.cancelPending(id, request.getSubmissionRound(), now);
        auditService.record(id, "PURCHASE_REQUEST", id, AuditActions.REQUEST_WITHDRAWN, user,
                "申请人撤回第 " + request.getSubmissionRound() + " 轮采购申请，流程终止");
        return getDetail(id, user);
    }

    @Transactional(readOnly = true)
    public RequestDetailView getDetail(Long id, AuthUser user) {
        PurchaseRequest request = requireRequest(id);
        List<ApprovalTask> tasks = taskMapper.findByRequestId(id);
        if (!canView(request, user, tasks)) {
            throw BusinessException.forbidden("无权查看该采购申请");
        }
        ApprovalTask currentTask = findCurrentTask(request, tasks);
        PaymentOrder payment = paymentOrderMapper.findByRequestId(id);
        RequestDetailView view = new RequestDetailView();
        view.setId(request.getId());
        view.setRequestNo(request.getRequestNo());
        view.setTitle(request.getTitle());
        view.setPurpose(request.getPurpose());
        view.setDepartmentId(request.getDepartmentId());
        Department department = departmentMapper.findById(request.getDepartmentId());
        view.setDepartmentName(department == null ? null : department.getName());
        view.setApplicantId(request.getApplicantId());
        User applicant = userMapper.findById(request.getApplicantId());
        view.setApplicantName(applicant == null ? null : applicant.getDisplayName());
        view.setApplicantUsername(applicant == null ? null : applicant.getUsername());
        view.setTotalAmount(request.getTotalAmount());
        view.setCurrency(request.getCurrency());
        view.setStatus(request.getStatus());
        view.setCurrentNodeOrder(request.getCurrentNodeOrder());
        if (currentTask != null) {
            view.setCurrentNodeName(currentTask.getNodeName());
            view.setCurrentApproverRole(currentTask.getRequiredRole());
        }
        view.setRuleId(request.getRuleId());
        view.setRuleVersion(request.getRuleVersion());
        view.setRuleSnapshot(parseSnapshot(request.getRuleSnapshot()));
        view.setSubmissionRound(request.getSubmissionRound());
        view.setVersion(request.getVersion());
        view.setPayeeName(request.getPayeeName());
        view.setPayeeBank(request.getPayeeBank());
        view.setPayeeAccount(request.getPayeeAccount());
        view.setSubmittedAt(request.getSubmittedAt());
        view.setApprovedAt(request.getApprovedAt());
        view.setPaidAt(request.getPaidAt());
        view.setCreatedAt(request.getCreatedAt());
        view.setUpdatedAt(request.getUpdatedAt());
        List<RequestItemView> itemViews = itemMapper.findByRequestId(id).stream()
                .map(i -> new RequestItemView(i.getId(), i.getLineNo(), i.getItemName(), i.getSpecification(),
                        i.getUnit(), i.getQuantity(), i.getUnitPrice(), i.getSubtotal()))
                .toList();
        view.setItems(itemViews);
        view.setTasks(tasks);
        List<ApprovalRecord> records = recordMapper.findByRequestId(id);
        view.setApprovalRecords(records);
        view.setTimeline(auditLogMapper.findByRequestId(id));
        view.setPayment(payment);
        view.setAllowedActions(allowedActions(request, user, currentTask, payment));
        return view;
    }

    public boolean canActOnCurrentTask(PurchaseRequest request, AuthUser user, ApprovalTask task) {
        if (!RequestStatus.PENDING_APPROVAL.name().equals(request.getStatus()) || task == null) {
            return false;
        }
        if (!TaskStatus.PENDING.equals(task.getStatus())) {
            return false;
        }
        if (!Objects.equals(task.getRequestId(), request.getId())
                || !Objects.equals(task.getRoundNo(), request.getSubmissionRound())
                || !Objects.equals(task.getNodeOrder(), request.getCurrentNodeOrder())) {
            return false;
        }
        if (task.getAssigneeId() != null) {
            return task.getAssigneeId().equals(user.getId()) && user.hasRole(task.getRequiredRole());
        }
        return user.hasRole(task.getRequiredRole());
    }

    public boolean canView(PurchaseRequest request, AuthUser user, List<ApprovalTask> tasks) {
        if (user.hasRole(Roles.ADMIN)) {
            return true;
        }
        if (request.getApplicantId().equals(user.getId())) {
            return true;
        }
        if (RequestStatus.DRAFT.name().equals(request.getStatus())) {
            return false;
        }
        Department department = departmentMapper.findById(request.getDepartmentId());
        if (department != null && user.hasRole(Roles.DEPT_MANAGER) && user.getId().equals(department.getManagerId())) {
            return true;
        }
        for (ApprovalTask task : tasks) {
            if (task.getAssigneeId() != null && task.getAssigneeId().equals(user.getId())) {
                return true;
            }
            if (task.getAssigneeId() == null && user.hasRole(task.getRequiredRole())) {
                return true;
            }
        }
        return user.hasPermission(Roles.PERM_PAYMENT_VIEW) && RequestStatus.PAYMENT_STAGE.contains(request.getStatus());
    }

    public PurchaseRequest requireRequest(Long id) {
        PurchaseRequest request = requestMapper.findById(id);
        if (request == null) {
            throw BusinessException.notFound("采购申请不存在");
        }
        return request;
    }

    private List<String> allowedActions(PurchaseRequest request, AuthUser user, ApprovalTask currentTask, PaymentOrder payment) {
        List<String> actions = new ArrayList<>();
        boolean owner = request.getApplicantId().equals(user.getId());
        String status = request.getStatus();
        if (owner && RequestStatus.DRAFT.name().equals(status)) {
            actions.add("EDIT");
            actions.add("SUBMIT");
        }
        if (owner && RequestStatus.RETURNED.name().equals(status)) {
            actions.add("EDIT");
            actions.add("RESUBMIT");
        }
        if (owner && RequestStatus.PENDING_APPROVAL.name().equals(status)) {
            actions.add("WITHDRAW");
        }
        if (canActOnCurrentTask(request, user, currentTask)) {
            actions.add("APPROVE");
            actions.add("REJECT");
            actions.add("RETURN");
        }
        if (user.hasPermission(Roles.PERM_PAYMENT_EXECUTE)) {
            if (RequestStatus.APPROVED.name().equals(status)) {
                actions.add("PAY");
            }
            if (RequestStatus.PAYING.name().equals(status)) {
                actions.add("SYNC");
            }
            if (RequestStatus.PAYMENT_FAILED.name().equals(status) && payment != null
                    && payment.getAttemptNo() < payment.getMaxAttempts()) {
                actions.add("RETRY");
            }
        }
        return actions;
    }

    private ApprovalTask findCurrentTask(PurchaseRequest request, List<ApprovalTask> tasks) {
        if (request.getCurrentNodeOrder() == null || request.getSubmissionRound() == null) {
            return null;
        }
        return tasks.stream()
                .filter(t -> Objects.equals(t.getRoundNo(), request.getSubmissionRound())
                        && Objects.equals(t.getNodeOrder(), request.getCurrentNodeOrder()))
                .findFirst().orElse(null);
    }

    private Long resolveManagerForNodes(Department department, List<ApprovalRuleNode> nodes) {
        boolean needsDepartmentManager = nodes.stream().anyMatch(n -> Roles.DEPT_MANAGER.equals(n.getApproverRole()));
        if (!needsDepartmentManager) {
            return null;
        }
        if (department == null || department.getManagerId() == null) {
            throw BusinessException.conflict("所在部门尚未配置部门负责人，暂时无法提交，请联系管理员");
        }
        User manager = userMapper.findById(department.getManagerId());
        if (manager == null || manager.getEnabled() == null || manager.getEnabled() != 1
                || !roleMapper.findCodesByUserId(manager.getId()).contains(Roles.DEPT_MANAGER)) {
            throw BusinessException.conflict("部门负责人配置无效或账号已停用，请联系管理员");
        }
        return manager.getId();
    }

    private void validateForSubmit(PurchaseRequest request) {
        if (!StringUtils.hasText(request.getPurpose())) {
            throw BusinessException.badRequest("提交前请填写采购用途");
        }
        if (!StringUtils.hasText(request.getPayeeName()) || !StringUtils.hasText(request.getPayeeBank())
                || !StringUtils.hasText(request.getPayeeAccount())) {
            throw BusinessException.badRequest("提交前请完整填写收款方名称、开户行和收款账号");
        }
        List<PurchaseRequestItem> items = itemMapper.findByRequestId(request.getId());
        if (items.isEmpty()) {
            throw BusinessException.badRequest("提交前至少需要一条采购明细");
        }
        if (request.getTotalAmount() == null || request.getTotalAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw BusinessException.badRequest("采购申请总金额必须大于 0");
        }
    }

    private void requireOwner(PurchaseRequest request, AuthUser user) {
        if (!request.getApplicantId().equals(user.getId())) {
            throw BusinessException.forbidden("只有申请人本人可以操作该申请");
        }
    }

    private void checkVersion(Integer actual, Integer supplied) {
        if (supplied == null) {
            throw BusinessException.badRequest("缺少版本号");
        }
        if (!actual.equals(supplied)) {
            throw BusinessException.conflict("申请单已被更新，请刷新后重试");
        }
    }

    private void requirePermission(AuthUser user, String permission, String message) {
        if (!user.hasPermission(permission)) {
            throw BusinessException.forbidden(message);
        }
    }

    private CalculatedContent calculate(RequestSaveRequest requestBody) {
        String title = requestBody.title().trim();
        String purpose = requestBody.purpose() == null ? "" : requestBody.purpose().trim();
        String payeeName = requestBody.payeeName() == null ? "" : requestBody.payeeName().trim();
        String payeeBank = requestBody.payeeBank() == null ? "" : requestBody.payeeBank().trim();
        String payeeAccount = requestBody.payeeAccount() == null ? "" : requestBody.payeeAccount().trim();
        List<PurchaseRequestItem> items = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        int lineNo = 1;
        for (RequestItemInput input : requestBody.items()) {
            BigDecimal quantity = input.quantity().stripTrailingZeros();
            BigDecimal unitPrice = input.unitPrice().setScale(2, RoundingMode.HALF_UP);
            BigDecimal subtotal = quantity.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);
            PurchaseRequestItem item = new PurchaseRequestItem();
            item.setLineNo(lineNo++);
            item.setItemName(input.itemName().trim());
            item.setSpecification(input.specification() == null ? "" : input.specification().trim());
            item.setUnit(input.unit().trim());
            item.setQuantity(quantity);
            item.setUnitPrice(unitPrice);
            item.setSubtotal(subtotal);
            items.add(item);
            total = total.add(subtotal);
        }
        return new CalculatedContent(title, purpose, payeeName, payeeBank, payeeAccount, items, total.setScale(2, RoundingMode.HALF_UP));
    }

    private void insertItems(Long requestId, List<PurchaseRequestItem> items, LocalDateTime now) {
        for (PurchaseRequestItem item : items) {
            item.setRequestId(requestId);
            item.setCreatedAt(now);
            itemMapper.insert(item);
        }
    }

    private RuleSnapshot parseSnapshot(String json) {
        if (!StringUtils.hasText(json)) {
            return null;
        }
        try {
            return objectMapper.readValue(json, RuleSnapshot.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("审批规则快照解析失败", e);
        }
    }

    private String normalizeStatus(String status) {
        if (!StringUtils.hasText(status)) {
            return null;
        }
        String value = status.trim().toUpperCase();
        if (!RequestStatus.isValid(value)) {
            throw BusinessException.badRequest("无效的申请状态筛选条件");
        }
        return value;
    }

    private String normalizeKeyword(String keyword) {
        return StringUtils.hasText(keyword) ? keyword.trim() : null;
    }

    private record CalculatedContent(String title, String purpose, String payeeName, String payeeBank,
                                     String payeeAccount, List<PurchaseRequestItem> items, BigDecimal totalAmount) {
    }
}
