package com.procureflow.config;

import com.procureflow.domain.Roles;
import com.procureflow.entity.ApprovalRule;
import com.procureflow.entity.ApprovalRuleNode;
import com.procureflow.entity.Department;
import com.procureflow.entity.Role;
import com.procureflow.entity.User;
import com.procureflow.mapper.ApprovalRuleMapper;
import com.procureflow.mapper.ApprovalRuleNodeMapper;
import com.procureflow.mapper.DepartmentMapper;
import com.procureflow.mapper.RoleMapper;
import com.procureflow.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class DemoDataInitializer implements ApplicationRunner {

    public static final String DEMO_PASSWORD = "Procure@123";

    private final DepartmentMapper departmentMapper;
    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final ApprovalRuleMapper ruleMapper;
    private final ApprovalRuleNodeMapper nodeMapper;
    private final PasswordEncoder passwordEncoder;

    @Value("${procureflow.seed.enabled:true}")
    private boolean seedEnabled;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!seedEnabled) {
            log.info("Demo data seeding disabled");
            return;
        }
        if (userMapper.count() > 0 || roleMapper.count() > 0) {
            log.info("Existing data detected, skip demo data seeding");
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        Map<String, Role> roles = new LinkedHashMap<>();
        roles.put(Roles.EMPLOYEE, createRole(Roles.EMPLOYEE, "普通员工", "发起、编辑、提交与撤回报销范围内的本人采购申请"));
        roles.put(Roles.DEPT_MANAGER, createRole(Roles.DEPT_MANAGER, "部门负责人", "审批本部门申请，并可为本人发起申请"));
        roles.put(Roles.FINANCE_REVIEWER, createRole(Roles.FINANCE_REVIEWER, "财务复核", "复核通过审批流的采购申请"));
        roles.put(Roles.FINANCE_MANAGER, createRole(Roles.FINANCE_MANAGER, "财务负责人", "终审大额采购，查看付款与审计"));
        roles.put(Roles.CASHIER, createRole(Roles.CASHIER, "出纳", "发起付款、重试失败付款、主动同步网关状态"));
        roles.put(Roles.ADMIN, createRole(Roles.ADMIN, "系统管理员", "维护审批规则，查看付款与全局审计日志"));

        Department rd = createDepartment("RD", "研发部", now);
        Department marketing = createDepartment("MKT", "市场部", now);
        Department financeDept = createDepartment("FIN", "财务部", now);
        Department adminDept = createDepartment("GA", "行政部", now);

        String passwordHash = passwordEncoder.encode(DEMO_PASSWORD);
        User admin = createUser("admin", "系统管理员", "admin@procureflow.local", adminDept.getId(), passwordHash, now);
        User zhangsan = createUser("zhangsan", "张三", "zhangsan@procureflow.local", rd.getId(), passwordHash, now);
        User lisi = createUser("lisi", "李四", "lisi@procureflow.local", rd.getId(), passwordHash, now);
        User wangwu = createUser("wangwu", "王五", "wangwu@procureflow.local", marketing.getId(), passwordHash, now);
        User finance = createUser("finance", "陈静", "finance@procureflow.local", financeDept.getId(), passwordHash, now);
        User financeMgr = createUser("finance_mgr", "周明", "finance.mgr@procureflow.local", financeDept.getId(), passwordHash, now);
        User cashier = createUser("cashier", "赵敏", "cashier@procureflow.local", financeDept.getId(), passwordHash, now);

        assign(zhangsan, roles.get(Roles.EMPLOYEE));
        assign(lisi, roles.get(Roles.DEPT_MANAGER));
        assign(wangwu, roles.get(Roles.EMPLOYEE));
        assign(finance, roles.get(Roles.FINANCE_REVIEWER));
        assign(financeMgr, roles.get(Roles.FINANCE_MANAGER));
        assign(cashier, roles.get(Roles.CASHIER));
        assign(admin, roles.get(Roles.ADMIN));

        departmentMapper.updateManager(rd.getId(), lisi.getId(), now);
        departmentMapper.updateManager(marketing.getId(), lisi.getId(), now);
        departmentMapper.updateManager(financeDept.getId(), financeMgr.getId(), now);
        departmentMapper.updateManager(adminDept.getId(), admin.getId(), now);

        createRule("日常小额采购", null, "0.00", "5000.00", List.of(
                node("部门负责人审批", Roles.DEPT_MANAGER)), admin, now);
        createRule("常规采购审批", null, "5000.00", "50000.00", List.of(
                node("部门负责人审批", Roles.DEPT_MANAGER),
                node("财务复核", Roles.FINANCE_REVIEWER)), admin, now);
        createRule("重大采购审批", null, "50000.00", null, List.of(
                node("部门负责人审批", Roles.DEPT_MANAGER),
                node("财务复核", Roles.FINANCE_REVIEWER),
                node("财务负责人审批", Roles.FINANCE_MANAGER)), admin, now);
        log.info("Demo data seeded: {} departments, 7 users, 3 approval rules. Demo password: {}", 4, DEMO_PASSWORD);
    }

    private Role createRole(String code, String name, String description) {
        Role role = new Role();
        role.setCode(code);
        role.setName(name);
        role.setDescription(description);
        roleMapper.insert(role);
        return role;
    }

    private Department createDepartment(String code, String name, LocalDateTime now) {
        Department department = new Department();
        department.setCode(code);
        department.setName(name);
        department.setCreatedAt(now);
        department.setUpdatedAt(now);
        departmentMapper.insert(department);
        return department;
    }

    private User createUser(String username, String displayName, String email, Long departmentId,
                            String passwordHash, LocalDateTime now) {
        User user = new User();
        user.setUsername(username);
        user.setDisplayName(displayName);
        user.setEmail(email);
        user.setDepartmentId(departmentId);
        user.setPasswordHash(passwordHash);
        user.setEnabled(1);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        userMapper.insert(user);
        return user;
    }

    private void assign(User user, Role role) {
        roleMapper.assignRole(user.getId(), role.getId());
    }

    private RuleNodeSeed node(String nodeName, String role) {
        return new RuleNodeSeed(nodeName, role);
    }

    private void createRule(String name, Long departmentId, String minAmount, String maxAmount,
                            List<RuleNodeSeed> nodes, User creator, LocalDateTime now) {
        ApprovalRule rule = new ApprovalRule();
        rule.setName(name);
        rule.setDepartmentId(departmentId);
        rule.setMinAmount(new BigDecimal(minAmount));
        rule.setMaxAmount(maxAmount == null ? null : new BigDecimal(maxAmount));
        rule.setEnabled(1);
        rule.setVersion(1);
        rule.setCreatedBy(creator.getId());
        rule.setUpdatedBy(creator.getId());
        rule.setCreatedAt(now);
        rule.setUpdatedAt(now);
        ruleMapper.insert(rule);
        int order = 1;
        for (RuleNodeSeed seed : nodes) {
            ApprovalRuleNode node = new ApprovalRuleNode();
            node.setRuleId(rule.getId());
            node.setNodeOrder(order++);
            node.setNodeName(seed.name());
            node.setApproverRole(seed.role());
            nodeMapper.insert(node);
        }
    }

    private record RuleNodeSeed(String name, String role) {
    }
}
