# ProcureFlow

**ProcureFlow — 企业采购申请与对公付款审批平台**

一个面向 ToB 内部采购场景的个人全栈项目：包括「员工提交采购申请 → 分级审批 → 出纳对公付款 → 外部回调确认 → 主动对账」链路。

前端使用 **Vue 3 + TypeScript + Vite + Ant Design Vue + Pinia**，后端使用 **Spring Boot 3 + MyBatis + MySQL 8 + Spring Security + Flyway**，支付网关是一个独立进程的 Node.js 模拟服务，全栈通过 Docker Compose 一键启动。

![工作台](docs/screenshots/02-dashboard.png)

## 目录

- [为什么做这个项目](#为什么做这个项目)
- [功能总览](#功能总览)
- [技术架构](#技术架构)
- [快速开始](#快速开始)
- [演示账号](#演示账号)
- [演示数据与模拟支付场景](#演示数据与模拟支付场景)
- [核心业务设计](#核心业务设计)
- [支付回调、幂等、重试与对账](#支付回调幂等重试与对账)
- [审计日志不可篡改](#审计日志不可篡改)
- [API 一览](#api-一览)
- [本地开发与测试](#本地开发与测试)
- [项目结构](#项目结构)
- [界面预览](#界面预览)
- [已验证内容与边界](#已验证内容与边界)

## 为什么做这个项目

企业内部采购系统的难点不是高并发，而是**业务正确性、权限边界、状态流转、资金安全与可追溯**。ProcureFlow 聚焦一个真实 P2P（Procure-to-Pay）闭环，重点体现：

- **可配置审批规则**：按部门与金额区间匹配审批链，提交时固化规则快照，管理员修改规则不影响在途申请；
- **全栈落地能力**：Vue 3 + Ant Design Vue 的真实业务页面，Java 17 + Spring Boot 3 + MyBatis + MySQL 的后端与表设计；
- **一致性与并发控制**：状态机、审批任务节点校验、数据库条件更新与版本号乐观锁；
- **跨系统回调与数据同步**：HMAC-SHA256 验签、事件 ID 幂等、重复/乱序/迟到回调处理、失败重试、丢回调主动对账补偿；
- **审计与数据权限**：RBAC 功能权限 + 数据范围校验，关键动作全链路审计，MySQL 触发器保证审计表只追加。

## 功能总览

| 模块 | 已实现能力 |
|---|---|
| 认证与权限 | JWT 登录、BCrypt 密码、6 类角色、方法级权限、数据范围校验（本人 / 本部门 / 审批节点 / 付款阶段） |
| 我的申请 | 草稿保存、编辑、提交、撤回、被退回后修改重提、驳回终态、分页/状态/关键字/日期筛选 |
| 采购申请 | 动态采购明细、后端重算数量 × 单价与小计、总金额按分四舍五入、完整的收款方信息 |
| 可配置审批规则 | 部门范围（全部或指定部门）、`[下限, 上限)` 金额区间、启用/停用、动态增删与排序审批节点、版本递增、区间重叠校验 |
| 审批流 | 提交时匹配规则并固化快照、按节点生成任务、部门负责人定点分配、财务角色池认领、同意/退回/驳回、意见留痕、多轮审批历史保留 |
| 乐观锁与并发 | 申请版本号 `version` + 条件更新，同一审批任务并发提交只有一个成功，其余返回 409 |
| 对公付款 | 出纳发起付款、第 N 次尝试、失败后重试、最大重试次数限制、网关状态手动同步、处理中失败保持状态等待对账 |
| 回调与对账 | 独立模拟网关、HMAC 签名回调、时间戳防重放窗口、事件幂等表、金额校验、旧尝试忽略、签名校验日志、定时对账、`NOT_FOUND` 时幂等补发 |
| 审计日志 | 申请/审批/付款/系统回调/规则变更统一记录，含操作人、角色、详情、traceId；分页与动作/关键字/日期查询 |
| 工作台 | 角色化欢迎区、我的申请统计、待审批/待付款待办数、最近申请、P2P 流程指引 |

## 技术架构

```mermaid
flowchart LR
    U[浏览器<br/>Vue 3 + TypeScript + Ant Design Vue] -->|/api 反向代理| N[Nginx 前端容器]
    N --> B[Spring Boot 3 后端<br/>Spring Security + JWT / MyBatis]
    B -->|JDBC + 版本号条件更新| DB[(MySQL 8<br/>Flyway V1 业务表 + V2 审计触发器)]
    B -->|X-Api-Key<br/>POST /payments| G[模拟支付网关容器<br/>Node.js 零依赖]
    B -->|GET /payments/:paymentNo<br/>主动对账| G
    G -.->|异步 HMAC-SHA256 签名回调<br/>POST /api/payments/callbacks/payment| B
```

**技术选型**

| 层 | 技术 |
|---|---|
| 前端 | Vue 3.5、TypeScript 5.6、Vite 5、Vue Router 4、Pinia 3、Ant Design Vue 4、Axios、Day.js |
| 后端 | Java 17、Spring Boot 3.3.5、Spring Security、Spring Validation、MyBatis 3、Flyway、JJWT、Actuator |
| 数据库 | MySQL 8.0（开发/测试另用 H2 MySQL 兼容模式跑自动化测试） |
| 模拟网关 | Node.js 22，仅使用内置 `http` / `crypto` / `fetch`，无第三方依赖 |
| 部署 | Docker Compose（MySQL、mock-payment、backend、frontend），Nginx 托管 SPA 并反向代理 `/api` |

## 快速开始

### 前置条件

- WSL2 Ubuntu（或任意 Linux / macOS）中安装 Docker Engine 与 Docker Compose v2；
- 本仓库所在 Windows 路径为 `D:\projects\ProcureFlow`，对应 WSL 内路径 `/mnt/d/projects/ProcureFlow`；
- 使用端口 `8088`（前端）、`8080`（后端）、`8090`（模拟网关）、`3307`（MySQL 映射到宿主机）。

### 一键启动

在 WSL Ubuntu 中：

```bash
cd /mnt/d/projects/ProcureFlow
docker compose up -d --build
docker compose ps
```

也可以直接在 Windows PowerShell 调用：

```powershell
wsl -e bash -lc "cd /mnt/d/projects/ProcureFlow && docker compose up -d --build"
```

启动后：

| 入口 | 地址 |
|---|---|
| Web 前端 | <http://localhost:8088> |
| 后端 API | <http://localhost:8080/api> |
| 后端健康检查 | <http://localhost:8080/actuator/health>（也可经前端 `/actuator/health`） |
| 模拟支付网关 | <http://localhost:8090>，健康检查 <http://localhost:8090/health> |
| MySQL | `localhost:3307`，数据库 `procureflow`，应用用户 `procureflow` |

首次启动时 MySQL 自动执行 Flyway 迁移（业务表 + 审计只追加触发器），随后 `DemoDataInitializer` 写入 4 个部门、7 个账号、3 条基础审批规则。前端由 Nginx 托管静态资源并代理 `/api`。

> 需要覆盖端口或密钥时，复制 [`.env.example`](.env.example) 为 `.env` 后修改。**演示默认密钥仅用于本地体验，公开部署前必须更换 `JWT_SECRET`、`PAYMENT_GATEWAY_API_KEY`、`PAYMENT_CALLBACK_SECRET` 与数据库密码。**

### 常用运维命令

```bash
cd /mnt/d/projects/ProcureFlow

docker compose ps
docker compose logs -f backend
docker compose logs -f mock-payment
docker compose restart backend
docker compose down                 # 停止，保留数据库卷
docker compose down -v && docker compose up -d   # 彻底重置数据库（只保留账号/部门/规则种子数据）
```

### 生成演示数据 / 运行真实端到端测试

仓库提供零依赖的 Node.js 脚本 [`scripts/smoke-e2e.mjs`](scripts/smoke-e2e.mjs)，通过前端 Nginx 代理调用真实后端与真实模拟网关，不会绕过任何业务逻辑：

```bash
node scripts/smoke-e2e.mjs
# 或指定地址
PROCUREFLOW_URL=http://localhost:8088 node scripts/smoke-e2e.mjs
```

脚本会创建一笔多节点审批并回调成功、一笔失败后重试成功、一笔丢回调由定时对账补偿、一笔付款失败待重试、一笔退回修改重提后通过、三笔分别停留在三个审批角色的申请、一笔已退回、一笔已驳回和一笔草稿，并断言各角色待办数量、付款队列、RBAC 与审计轨迹。

> 每运行一次会新增一批演示申请。需要干净数据时执行上面的 `docker compose down -v && docker compose up -d`，再按需重新运行脚本。当前正在运行的数据库已经运行过该脚本，并且额外通过浏览器 UI 提交了一笔「研发部人体工学键盘采购」。

## 演示账号

所有演示账号密码均为 **`Procure@123`**。登录页提供一键登录卡片（`wangwu` 可直接输入用户名与统一密码登录）。

| 用户名 | 姓名 | 角色 | 所属部门 | 演示视角 |
|---|---|---|---|---|
| `zhangsan` | 张三 | 普通员工 `EMPLOYEE` | 研发部 | 发起采购申请、编辑草稿、查看被退回申请、跟踪审批与付款 |
| `wangwu` | 王五 | 普通员工 `EMPLOYEE` | 市场部 | 第二申请人，演示不同部门共享部门负责人 |
| `lisi` | 李四 | 部门负责人 `DEPT_MANAGER` | 研发部 | 审批研发部/市场部申请；同时可为本人发起申请 |
| `finance` | 陈静 | 财务复核 `FINANCE_REVIEWER` | 财务部 | 复核常规与大额采购申请；可查看付款队列 |
| `finance_mgr` | 周明 | 财务负责人 `FINANCE_MANAGER` | 财务部 | 终审 5 万元以上大额申请；可查看审计日志与付款 |
| `cashier` | 赵敏 | 出纳 `CASHIER` | 财务部 | 发起付款、重试失败付款、同步网关状态、查看回调日志 |
| `admin` | 系统管理员 | 管理员 `ADMIN` | 行政部 | 维护审批规则、查看付款与全局审计日志 |

权限按最小职责划分：管理员不自动拥有发起申请或执行付款的权限；财务负责人可查看付款但不能执行付款；普通员工不能访问审批中心、付款中心、规则配置与审计日志。

## 演示数据与模拟支付场景

模拟支付网关 (`mock-payment`) 独立运行，付款结果由它异步签名回调给后端。**仅在模拟网关中**，根据收款账号尾号触发不同场景，方便演示：

| 收款账号尾号 | 模拟行为 | 用途 |
|---|---|---|
| `0000` 或其他（默认） | 约 1.5 秒后 `SUCCESS`，发送签名回调 | 正常付款成功路径 |
| `8888` | 首次尝试 `FAILED / CHANNEL_BUSY`，第 2 次起 `SUCCESS` | 演示失败 → 重试 → 成功 |
| `9999` | 每次尝试都 `FAILED / ACCOUNT_INVALID` | 演示持续失败、达到最大 3 次后禁止重试 |
| `7777` | 网关内部 `SUCCESS`，但故意**不发送回调** | 演示定时主动对账或手动「同步状态」补偿 |

当前演示数据包含：

- `PAID`：研发测试服务器与测试终端配件采购（两步审批 + 首次回调成功）；
- `PAID`：市场活动视频拍摄与剪辑服务（尾号 `8888`，首次失败，重试第 2 次成功）；
- `PAID`：数据安全合规咨询服务采购（尾号 `7777`，回调丢失，由系统对账任务自动恢复）；
- `PAYMENT_FAILED`：客服坐席降噪耳机采购（尾号 `9999`，可在出纳界面继续体验重试）；
- `APPROVED`：年度团队建设与培训服务采购（曾被退回，修改后从 6,800 元调为 3,200 元并重新提交，第二轮命中「日常小额采购」，等待出纳发起付款）；
- `PENDING_APPROVAL`：分别停留在部门负责人、财务复核、财务负责人三个节点的 5 万元级申请；另有浏览器新建的「研发部人体工学键盘采购」停留在部门负责人；
- `RETURNED`：市场部客户拜访差旅行程安排（王五可修改后重新提交）；
- `REJECTED`：办公室绿植租摆服务（驳回终态，无后续操作）；
- `DRAFT`：研发部季度技术书籍采购（可继续编辑或提交）。

## 核心业务设计

### 申请状态机

```mermaid
stateDiagram-v2
    [*] --> DRAFT: 创建草稿
    DRAFT --> PENDING_APPROVAL: 提交（第 1 轮）
    PENDING_APPROVAL --> PENDING_APPROVAL: 同意，进入下一节点
    PENDING_APPROVAL --> APPROVED: 最后一个节点同意
    PENDING_APPROVAL --> RETURNED: 退回修改
    PENDING_APPROVAL --> REJECTED: 驳回（终态）
    PENDING_APPROVAL --> WITHDRAWN: 申请人撤回（终态）
    RETURNED --> RETURNED: 申请人保存修改
    RETURNED --> PENDING_APPROVAL: 重新提交（轮次 + 1）
    APPROVED --> PAYING: 出纳发起付款
    PAYING --> PAID: 网关 SUCCESS
    PAYING --> PAYMENT_FAILED: 网关 FAILED
    PAYMENT_FAILED --> PAYING: 重试（尝试次数 + 1）
    PAID --> [*]
```

### 申请单与金额

- 表：`purchase_request`、`purchase_request_item`；行项目保存物品名称、规格、单位、数量（3 位小数）、单价（2 位小数）与小计；
- 后端不信任前端传入的金额，按 `quantity × unitPrice` 重新计算每条小计（`HALF_UP` 到分）并汇总总金额，前端只做同口径预估展示；
- 草稿/退回状态可编辑，编辑、提交、撤回、审批都携带当前 `version`，数据库 `WHERE version = ? AND status = ?` 条件更新；影响行数不是 1 即返回 `409 Conflict`；
- 新建时先用临时唯一编号插入取得自增 ID，再生成 `PRyyyyMMdd######`；付款单号为 `PAYyyyyMMdd######`。

### 审批规则匹配与快照

- 表：`approval_rule`、`approval_rule_node`；节点顺序 `node_order`，审批角色为 `DEPT_MANAGER` / `FINANCE_REVIEWER` / `FINANCE_MANAGER`；
- 区间为左闭右开 `[minAmount, maxAmount)`，`maxAmount = NULL` 表示不设上限；
- 同一部门（含全部部门通用）启用中的规则区间不能重叠；不同部门与通用规则可以重叠，匹配时**部门专项优先于通用规则**，其次按版本号从高到低；
- 种子规则：`[0, 5000)` 仅部门负责人审批；`[5000, 50000)` 部门负责人 + 财务复核；`[50000, +∞)` 部门负责人 + 财务复核 + 财务负责人；
- 提交时按部门与总金额匹配规则，将规则 ID、名称、版本号和全部节点序列化到申请的 `rule_snapshot`，并生成本轮 `approval_task`；
- **管理员编辑规则只递增版本并替换节点配置**，在途申请继续按各自快照流转；退回修改后重新提交会开启新一轮、按当时最新规则重新匹配，旧轮次任务与审批记录保留；
- 版本号同时用于规则更新的乐观并发：过期的 `version` 更新返回 `409`。

### 审批任务与数据权限

- 提交后为所有节点生成任务，但只有 `round_no = submission_round AND node_order = current_node_order` 且 `status = PENDING` 的任务是当前任务；
- 部门负责人节点在提交时解析并固定 `assignee_id = departments.manager_id`，并校验该负责人账号有效且具备 `DEPT_MANAGER` 角色；财务复核/财务负责人节点是角色任务池，任意持有所需角色的用户认领处理；
- 待办查询只展示当前用户有资格的当前节点任务；同意时同时条件更新任务状态和申请状态/下一节点，任何一步影响行数不为 1 都会回滚并返回冲突；
- 同意中间节点：任务 `APPROVED`，申请仍为 `PENDING_APPROVAL`，`current_node_order` 前进；最后一个节点同意：申请 `APPROVED` 并写 `approved_at`；
- 退回：当前任务 `RETURNED`，申请 `RETURNED`，其余 `PENDING` 任务 `CANCELLED`；驳回、撤回同理取消后续任务；
- `approval_record` 独立记录每轮每个节点的实际审批动作、操作人、角色、意见与时间；`audit_log` 同时记录全链路事件；
- 查看权限：管理员全局可见；申请人可见本人申请；部门负责人可见本人管理部门申请；审批人可见有本人任务（含角色池）的申请；具有 `PAYMENT_VIEW` 的用户可查看已进入付款阶段的申请；草稿仅申请人可见。

### 数据库表

| 表 | 说明 |
|---|---|
| `departments` / `users` / `roles` / `user_roles` | 部门、账号、角色、用户角色关系 |
| `approval_rule` / `approval_rule_node` | 版本化审批规则与节点 |
| `purchase_request` / `purchase_request_item` | 采购申请与明细（金额、状态、版本、规则快照、收款信息） |
| `approval_task` / `approval_record` | 各轮审批任务与审批动作记录 |
| `payment_order` | 一笔申请对应一张付款单（单号、尝试次数、上限、失败码/原因、对账状态） |
| `payment_processed_event` | 已处理付款结果事件（`event_id` 主键，幂等闸门） |
| `payment_callback_log` | 收到的回调/拒绝记录（原始报文、验签结果、处理状态、traceId） |
| `audit_log` | 只追加审计日志（MySQL V2 迁移添加禁止 UPDATE/DELETE 的触发器） |

## 支付回调、幂等、重试与对账

### 付款流程

1. 审批通过后，出纳调用 `POST /api/payments/requests/{requestId}`；
2. 本地事务内创建 `payment_order`（`PROCESSING`、`attempt_no = 1`、`max_attempts = 3`），条件更新申请 `APPROVED → PAYING`，写审计；事务提交后才调用网关，避免把远程调用混入本地事务；
3. 后端调用模拟网关 `POST /payments`（`X-Api-Key`），成功受理返回 `202 PROCESSING`；若连接失败/超时，付款单保持 `PROCESSING` 并记录 `last_error`，等待主动对账补偿；
4. 网关约 1.5 秒后异步回调 `POST /api/payments/callbacks/payment`，后端验签、记录日志、幂等处理成功后更新付款单与申请状态为 `PAID` 或 `PAYMENT_FAILED`；
5. 失败后出纳可重试：`POST /api/payments/{paymentNo}/retry` 在同一付款单号上递增 `attempt_no`（不超过 `max_attempts`）并重新下发；超过上限返回 `409`。

### 回调签名

- 请求头：`X-Mock-Signature`、`X-Mock-Timestamp`（毫秒时间戳）；
- 签名算法：`hex(HMAC_SHA256(callbackSecret, timestamp + "." + rawRequestBody))`；
- 后端直接读取原始字节验签，使用常量时间比较；时间戳超出 `PAYMENT_CALLBACK_TOLERANCE_SECONDS`（默认 300 秒）视为无效；
- 验签失败写入 `payment_callback_log`（`signatureValid = 0`、`processStatus = REJECTED_SIGNATURE`）并返回 `401`，不会变更业务状态；
- 网关与后端共享 `PAYMENT_CALLBACK_SECRET`，该默认值仅用于本地演示。

### 幂等、重复、乱序与异常

- **事件幂等**：进入处理事务后先执行 `INSERT IGNORE INTO payment_processed_event(event_id, ...)`；影响行数为 `0` 说明是重复事件，记录 `DUPLICATE` 并返回成功 ACK，不重复修改状态。回调日志会同时保留原始回执与重复回执；
- **金额校验**：回调金额与付款单金额不一致时忽略并写审计告警，不变更状态；
- **状态机保护**：仅 `PROCESSING` 付款单能应用结果；已成功/已失败后的旧结果记录 `IGNORED`，不回退状态；
- **尝试次数校验**：回调 `attemptNo` 必须等于付款单当前 `attempt_no`，迟到或旧尝试的回调不会影响新一次重试；
- **回调日志**：`RECEIVED → PROCESSED / DUPLICATE / IGNORED / FAILED` 全链路可查，含原始报文、验签结果、事件 ID、处理消息与 traceId；
- **重试上限**：默认 3 次；达到上限后界面禁用「重试付款」，后端也拒绝并提示核查；
- **同步接口**：`POST /api/payments/{paymentNo}/sync` 允许出纳随时主动查询网关；返回 `SUCCESS/FAILED` 时走同一幂等入账流程，仍在处理则清空 `lastError` 并更新最近检查时间。

### 主动对账补偿丢了回调怎么办？

`ReconciliationScheduler` 按 `PAYMENT_RECONCILE_DELAY_MS` 定时运行（Compose 中为 3 秒），查询超过 `PAYMENT_RECONCILE_STALE_SECONDS`（Compose 中为 6 秒）未被检查的 `PROCESSING` 付款单并调用网关查询接口：

- 网关返回 `SUCCESS/FAILED`：通过 `PaymentResultService.applyReconciliation` 走与回调相同的事件幂等入账流程，审计操作人为「系统对账任务」；
- 网关返回 `PROCESSING`：清除旧的传输错误并更新 `last_checked_at`，等待下次检查或回调；
- 网关返回 `NOT_FOUND`（例如首次下发时网关不可达，指令从未送达）：使用**相同付款单号、相同尝试次数**幂等补发指令，并记录审计；
- 查询本身失败：写入 `last_checked_at/last_error`，不改变付款状态，等待下个周期重试。

这体现的是工程上可实现的「至少一次投递 + 消费端幂等 + 主动对账」，而不是假设网络和回调永远可靠。

## 审计日志不可篡改

- 应用层 `AuditLogMapper` 只提供 INSERT 与 SELECT，没有任何更新或删除接口；所有业务服务通过 `AuditService` 追加记录，自动携带 `traceId`；
- MySQL 迁移 `V2__audit_log_append_only.sql` 创建 `trg_audit_log_no_update` 与 `trg_audit_log_no_delete` 触发器，直接 `UPDATE` / `DELETE` `audit_log` 会报错：

```text
ERROR 1644 (45000): audit_log is append-only; UPDATE is not allowed
ERROR 1644 (45000): audit_log is append-only; DELETE is not allowed
```

- 非 SUPER 的应用账号在开启 binlog 的 MySQL 上创建触发器需要 `log_bin_trust_function_creators=1`，Compose 已为演示环境配置；生产环境应由 DBA 评估权限与备份/归档策略；
- H2 测试环境只执行通用 V1 迁移，MySQL 部署额外执行 `mysql/V2`。

## API 一览

统一响应格式：`{ "code": 0, "message": "success", "data": ... }`；失败使用 HTTP 状态码（400 参数错误、401 未认证/签名失败、403 无权限、404 不存在、409 版本冲突/状态冲突、422 未匹配到规则、502 网关异常）。分页响应 `data` 为 `{ items, total, page, size, pages }`。除登录与回调外均要求 `Authorization: Bearer <token>`。

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| POST | `/api/auth/login` | 公开 | 登录，返回 JWT 与用户角色/权限 |
| GET | `/api/auth/me` | 登录 | 当前用户信息 |
| GET | `/api/dashboard/summary` | 登录 | 工作台统计与最近申请 |
| GET | `/api/requests/mine` | 登录 | 我的申请分页/状态/关键字/日期 |
| POST | `/api/requests` | `REQUEST_CREATE` | 创建草稿 |
| GET | `/api/requests/{id}` | 数据权限 | 申请详情、明细、任务、审批记录、时间线、付款与可执行动作 |
| PUT | `/api/requests/{id}` | 申请人 | 编辑草稿/退回申请（需 `version`） |
| POST | `/api/requests/{id}/submit` | 申请人 | 提交或重新提交（需 `version`） |
| POST | `/api/requests/{id}/withdraw` | 申请人 | 撤回审批中申请 |
| GET | `/api/approvals/todo` | `REQUEST_APPROVE` | 待我审批 |
| GET | `/api/approvals/history` | `REQUEST_APPROVE` | 我的已处理记录 |
| POST | `/api/approvals/tasks/{taskId}/decision` | 节点有权审批人 | `{ action: APPROVE\|REJECT\|RETURN, version, comment }` |
| GET | `/api/payments` | `PAYMENT_VIEW` | 付款队列（按申请状态筛选） |
| POST | `/api/payments/requests/{requestId}` | `PAYMENT_EXECUTE` | 发起付款 |
| POST | `/api/payments/{paymentNo}/retry` | `PAYMENT_EXECUTE` | 失败重试 |
| POST | `/api/payments/{paymentNo}/sync` | `PAYMENT_EXECUTE` | 主动同步网关状态 |
| GET | `/api/payments/{paymentNo}/callbacks` | `PAYMENT_VIEW` | 付款回调日志 / 原始报文 |
| POST | `/api/payments/callbacks/payment` | HMAC 验签 | 模拟网关异步结果回调 |
| GET | `/api/approval-rules` | `RULE_MANAGE` | 规则列表 |
| POST | `/api/approval-rules` | `RULE_MANAGE` | 新建规则 |
| PUT | `/api/approval-rules/{id}` | `RULE_MANAGE` | 编辑规则并生成新版本（需 `version`） |
| PATCH | `/api/approval-rules/{id}/status` | `RULE_MANAGE` | 启用/停用（需 `version`） |
| GET | `/api/audit-logs` | `AUDIT_VIEW` | 审计日志检索（动作、关键字、日期、申请 ID） |
| GET | `/api/meta/departments` | 登录 | 部门下拉选项 |
| GET | `/actuator/health` | 公开 | 健康检查 |

## 本地开发与测试

### 只启动依赖容器做本地开发

```bash
# 在 WSL 中启动 MySQL 与模拟网关（端口 3307 / 8090）
cd /mnt/d/projects/ProcureFlow
docker compose up -d mysql mock-payment
```

后端（Windows / WSL 均可，Java 17 + Maven 3.9）：

```powershell
cd D:\projects\ProcureFlow\backend
mvn spring-boot:run
```

后端默认连接 `jdbc:mysql://localhost:3307/procureflow`，模拟网关默认 `http://localhost:8090`。可按需用环境变量 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD`、`PAYMENT_GATEWAY_URL`、`PAYMENT_CALLBACK_SECRET` 等覆盖。

前端（Node.js 20+，pnpm 10/11）：

```powershell
cd D:\projects\ProcureFlow\frontend
pnpm install
pnpm dev
```

开发地址 <http://localhost:5173>，Vite 会将 `/api` 代理到 `http://localhost:8080`（可用 `VITE_DEV_PROXY_TARGET` 覆盖）。如本机 pnpm 提示忽略构建脚本，可使用 `pnpm install --ignore-scripts`（esbuild 通过可选平台二进制工作），或直接使用 Docker 构建验证。

### 自动化测试

```bash
# 后端：10 个集成测试（H2 MySQL 模式 + Flyway + MockMvc + MockBean 网关桩）
cd backend && mvn test

# 模拟网关：4 个内置测试（签名回调、首次失败重试、丢回调查询、永久失败）
cd mock-payment && node gateway.test.js

# 前端：严格 TypeScript 校验 + 生产构建
cd frontend && pnpm build
```

后端测试覆盖：

- `ProcureFlowWorkflowIntegrationTest`（8 个）：完整申请→两级审批→付款→验签回调→幂等重复→迟到失败不回退；撤回；退回/编辑/重提多轮；驳回终态；失败重试/旧尝试忽略/最大次数；无效签名/过期时间戳/金额不一致；网关传输失败与定时对账恢复；并发审批仅一个成功；
- `RuleManagementIntegrationTest`（1 个）：规则 CRUD、区间重叠、角色校验、部门专项优先、新版本与在途快照隔离、停用回退、规则审计与权限；
- `SecurityAndAccessIntegrationTest`（1 个）：登录/资料、各角色 RBAC、草稿私有性、我的申请筛选分页、工作台聚合。

### 浏览器验证

本次交付额外通过本机 Chrome（CDP 自动化真实交互）验证：

- 登录页演示账号一键登录；张三工作台、我的申请、已付款申请详情、新建申请表单；
- 李四审批中心与审批弹窗；出纳付款中心与回调日志抽屉；管理员审批规则列表/新建弹窗与审计日志；
- 在浏览器中真实填写一张新申请 → 前端实时计算合计 `¥1,197.00` → 保存草稿 → 跳转编辑页 → 提交审批 → 进入详情页显示「审批中」；
- 全程 **0 个运行时 JS 异常、0 个失败 API 响应**。

## 项目结构

```text
ProcureFlow/
├─ backend/                              Spring Boot 3 后端
│  ├─ Dockerfile                         多阶段 Maven 构建 → Temurin 17 JRE
│  ├─ pom.xml
│  └─ src/
│     ├─ main/java/com/procureflow/
│     │  ├─ common/                      ApiResponse、PageResult、异常处理、TraceId
│     │  ├─ config/                      Security、JWT、支付属性、演示数据初始化
│     │  ├─ controller/                  认证、申请、审批、付款、回调、规则、审计、工作台
│     │  ├─ domain/                      角色权限、状态与审计动作常量
│     │  ├─ dto/                         请求/响应/视图/快照
│     │  ├─ entity/ + mapper/            MyBatis 实体与注解 SQL Mapper
│     │  ├─ gateway/                     支付网关客户端与传输 DTO
│     │  ├─ security/                    AuthUser、JWT 签发解析、认证过滤器
│     │  └─ service/                     业务服务、支付结果/回调/对账调度
│     ├─ main/resources/
│     │  ├─ db/migration/common/         V1 通用业务表迁移（MySQL/H2 共用）
│     │  ├─ db/migration/mysql/          V2 审计只追加触发器（MySQL）
│     │  └─ application.yml
│     └─ test/                           集成测试与测试配置
├─ frontend/                             Vue 3 + TypeScript 前端
│  ├─ Dockerfile                         Node/pnpm 构建 → Nginx
│  ├─ nginx.conf                         SPA fallback + /api 反向代理
│  ├─ src/api/                           Axios 封装、鉴权拦截、API 模块
│  ├─ src/stores/                        Pinia auth / badges
│  ├─ src/layouts/AppLayout.vue          侧边导航 + 顶栏用户区
│  ├─ src/views/                         登录、工作台、申请列表/表单/详情、审批、付款、规则、审计、403
│  ├─ src/styles/main.css                设计变量与全局风格
│  └─ src/types/ + src/utils/            TS 类型、金额/时间格式化、状态/动作/角色映射
├─ mock-payment/                         独立模拟支付网关（Node.js 零依赖）
│  ├─ server.js                          HMAC 回调、幂等指令、场景模拟
│  ├─ gateway.test.js                    4 个单元/集成测试
│  └─ Dockerfile
├─ scripts/smoke-e2e.mjs                 真实全栈端到端冒烟 + 演示数据生成
├─ docs/screenshots/                     UI 实拍截图
├─ docker-compose.yml                    MySQL + mock-payment + backend + frontend
├─ .env.example
└─ README.md
```

## 界面预览

### 登录与工作台

![登录页](docs/screenshots/01-login.png)

![张三工作台](docs/screenshots/02-dashboard.png)

### 采购申请与审批

![我的申请](docs/screenshots/03-my-requests.png)

![已付款申请详情](docs/screenshots/04-request-detail.png)

![新建采购申请](docs/screenshots/05-request-form.png)

![审批中心](docs/screenshots/06-approval-center.png)

![审批弹窗](docs/screenshots/07-approval-modal.png)

### 付款与回调

![付款管理](docs/screenshots/08-payment-center.png)

![回调日志抽屉](docs/screenshots/09-callback-drawer.png)

### 规则配置与审计

![审批规则](docs/screenshots/10-rule-config.png)

![审计日志](docs/screenshots/11-audit-log.png)

## 已验证内容与边界

### 本次交付实际验证

- `mvn test`：**10 个后端集成测试全部通过**（8 工作流 + 1 规则 + 1 安全）；
- `node gateway.test.js`：**4 个模拟网关测试全部通过**；
- `vue-tsc -b` 与 Vite 生产构建通过，Docker 前端镜像 Nginx 健康；
- Docker Compose 四个容器均 healthy，MySQL Flyway V1 + V2 成功，后端启动自动写入演示数据；
- `scripts/smoke-e2e.mjs` 在真实 Docker 栈上通过：包括真实 HTTP 回调成功、真实失败后重试成功、真实丢回调由定时对账在约 7 秒内恢复；
- 实际通过 MySQL 执行 UPDATE / DELETE 审计日志分别被触发器以 `ERROR 1644` 拒绝，数据行数与内容未改变；
- Chrome 无头浏览器真实交互通过全部核心页面与 UI 新建/保存草稿/提交申请，0 运行时异常、0 失败接口。

### 当前未包含 / 后续可扩展

- 不包含真实银行/银企直联、发票 OCR、完整 BPMN 可视化设计器、供应商商城、库存与高并发秒杀；这些超出本项目聚焦的审批与付款闭环；
- 可选 AI 只读审批助手（原规划 P2）**未实现**，本版本优先把 P0/P1 的规则、权限、一致性、回调与对账做扎实；
- Redis / RabbitMQ 未引入，当前持久化与幂等依赖 MySQL 唯一约束与事务，适合单实例演示；水平扩展时可将定时对账改为分布式调度与行锁抢占；
- 模拟网关状态保存在内存中，重启后清空，仅用于演示；后端主动对账对 `NOT_FOUND` 有幂等补发兜底；
- 审计「不可篡改」为应用层只追加 + MySQL 触发器，不等同于生产级 WORM 存储/外部存证；生产部署还应更换默认密钥、启用 HTTPS、限制数据库与网关网络、配置备份归档与告警。
