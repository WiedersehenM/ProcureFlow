#!/usr/bin/env node
/**
 * ProcureFlow real end-to-end smoke test + demo data generator.
 *
 * Prerequisites: `docker compose up -d --build` is healthy. Uses only Node's built-in fetch.
 * It talks to the public API through the frontend Nginx proxy by default, so it also verifies the proxy.
 * Every payment callback / reconciliation in this script is real: the backend calls the separate
 * mock-payment container, which asynchronously signs and posts callbacks back to the backend.
 *
 * Usage:
 *   node scripts/smoke-e2e.mjs
 *   PROCUREFLOW_URL=http://localhost:8088 node scripts/smoke-e2e.mjs
 *
 * Running it twice adds another set of demo requests. Reset with:
 *   docker compose down -v && docker compose up -d
 */

const BASE = (process.env.PROCUREFLOW_URL || 'http://localhost:8088').replace(/\/+$/, '')
const API = `${BASE}/api`
const PASSWORD = 'Procure@123'
const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms))
const stamp = new Date().toISOString().slice(0, 16).replace('T', ' ')

const created = []

function assert(condition, message) {
  if (!condition) throw new Error(`Assertion failed: ${message}`)
}

async function api(path, { method = 'GET', token, body } = {}) {
  const headers = { Accept: 'application/json' }
  if (token) headers.Authorization = `Bearer ${token}`
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  let response
  try {
    response = await fetch(`${API}${path}`, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) })
  } catch (error) {
    throw new Error(`Cannot reach ${API}${path}: ${error.cause?.message || error.message}`)
  }
  const text = await response.text()
  let json = null
  try {
    json = text ? JSON.parse(text) : null
  } catch {
    throw new Error(`Non-JSON response from ${method} ${path}: HTTP ${response.status} ${text.slice(0, 180)}`)
  }
  if (!response.ok || json?.code !== 0) {
    const error = new Error(`${method} ${path} -> HTTP ${response.status}: ${json?.message || text.slice(0, 180)}`)
    error.status = response.status
    throw error
  }
  return json.data
}

async function login(username) {
  const result = await api('/auth/login', { method: 'POST', body: { username, password: PASSWORD } })
  assert(result.token && result.user?.username === username, `login ${username}`)
  return result.token
}

function item(itemName, specification, unit, quantity, unitPrice) {
  return { itemName, specification, unit, quantity, unitPrice }
}

function draft(title, purpose, items, payeeName, payeeBank, payeeAccount) {
  return { title, purpose, payeeName, payeeBank, payeeAccount, items }
}

async function createDraft(token, payload) {
  const saved = await api('/requests', { method: 'POST', token, body: payload })
  assert(saved.status === 'DRAFT', `created draft for ${payload.title}`)
  return saved
}

async function createAndSubmit(token, payload) {
  const saved = await createDraft(token, payload)
  const submitted = await api(`/requests/${saved.id}/submit`, { method: 'POST', token, body: { version: saved.version } })
  assert(submitted.status === 'PENDING_APPROVAL', `submitted ${payload.title}`)
  return submitted
}

async function detail(token, id) {
  return api(`/requests/${id}`, { token })
}

function pendingTaskId(requestDetail, expectedNodeName) {
  const task = requestDetail.tasks.find((t) => t.roundNo === requestDetail.submissionRound
    && t.nodeOrder === requestDetail.currentNodeOrder
    && t.status === 'PENDING')
  assert(task, `pending task exists for ${requestDetail.requestNo} at ${expectedNodeName}`)
  if (expectedNodeName) assert(task.nodeName === expectedNodeName, `current node is ${expectedNodeName}, got ${task.nodeName}`)
  return task.id
}

async function decide(token, requestDetail, action, comment, expectedNodeName) {
  const taskId = pendingTaskId(requestDetail, expectedNodeName)
  return api(`/approvals/tasks/${taskId}/decision`, {
    method: 'POST', token, body: { action, version: requestDetail.version, comment },
  })
}

async function waitFor(label, fn, predicate, timeoutMs = 25000) {
  const started = Date.now()
  let last
  while (Date.now() - started < timeoutMs) {
    last = await fn()
    if (predicate(last)) return { value: last, elapsedMs: Date.now() - started }
    await sleep(450)
  }
  throw new Error(`Timeout waiting for ${label} after ${timeoutMs}ms; last status=${last?.status}; payment=${last?.payment?.status}/${last?.payment?.attemptNo}; lastError=${last?.payment?.lastError || ''}`)
}

async function initiate(cashier, id) {
  const payment = await api(`/payments/requests/${id}`, { method: 'POST', token: cashier })
  assert(payment.status === 'PROCESSING' && payment.paymentNo?.startsWith('PAY'), `payment initiated for request ${id}`)
  return payment
}

function record(label, request, status, note = '') {
  created.push({ label, title: request.title, requestNo: request.requestNo, status, note })
  console.log(`  [${label}] ${request.requestNo} -> ${status}${note ? ` (${note})` : ''}`)
}

const receipts = {
  cloud: '6222020202020000',
  video: '6222020202028888',
  compliance: '6222020202027777',
  headsets: '6222020202029999',
}

async function main() {
  console.log(`ProcureFlow E2E smoke @ ${API}`)
  console.log(`Run tag: ${stamp}`)
  const [zhangsan, wangwu, lisi, finance, financeMgr, cashier, admin] = await Promise.all([
    login('zhangsan'), login('wangwu'), login('lisi'), login('finance'), login('finance_mgr'), login('cashier'), login('admin'),
  ])
  console.log('  logins OK for 7 demo accounts')

  // ---------------------------------------------------------------------------
  // 1. Happy path: 6000.01 -> department manager -> finance review -> payment -> signed callback.
  // ---------------------------------------------------------------------------
  console.log('\n[1] Happy path: multi-node approval, payment initiation, signed async callback')
  let d = await createAndSubmit(zhangsan, draft(
    '研发测试服务器与测试终端配件采购',
    '新项目联调环境现有测试机资源不足，需采购 2 台应用服务器及配套测试终端配件，用于持续集成与性能压测环境。',
    [
      item('企业级应用服务器', '8 核 16G，含一年原厂技术支持', '台', 2, 2500.00),
      item('测试终端扩展套件', '内存与扩展坞套装，兼容现有测试终端', '套', 1.5, 666.67),
    ],
    '云启科技（上海）有限公司', '招商银行上海张江支行', receipts.cloud,
  ))
  assert(d.totalAmount === 6000.01, 'backend rounded total to 6000.01')
  assert(d.ruleSnapshot?.ruleName === '常规采购审批' && d.ruleSnapshot.nodes.length === 2, 'matched two-node regular rule')
  d = await decide(lisi, d, 'APPROVE', '预算内，采购必要性充分，同意采购。', '部门负责人审批')
  d = await decide(finance, d, 'APPROVE', '采购明细与费用科目核对无误，同意。', '财务复核')
  assert(d.status === 'APPROVED', 'regular request approved after two nodes')
  const pay1 = await initiate(cashier, d.id)
  const paid1 = await waitFor('happy-path payment callback', () => detail(cashier, d.id), (r) => r.status === 'PAID')
  assert(paid1.value.payment.status === 'SUCCESS' && paid1.value.payment.attemptNo === 1, 'payment succeeded on first attempt')
  assert(paid1.value.timeline.some((e) => e.action === 'PAYMENT_SUCCESS'), 'payment success audit exists')
  record('paid/callback', d, 'PAID', `PAYMENT ${pay1.paymentNo}, callback in ${paid1.elapsedMs}ms`)

  // ---------------------------------------------------------------------------
  // 2. Failure -> retry -> success using mock account suffix 8888.
  // ---------------------------------------------------------------------------
  console.log('\n[2] Payment first attempt fails (account ending 8888), retry succeeds')
  d = await createAndSubmit(wangwu, draft(
    '市场活动视频拍摄与剪辑服务',
    '年度品牌发布会需要一支 3 分钟主视频及两支社交媒体短视频，包含脚本、拍摄、剪辑与后期调色。',
    [item('品牌发布会视频制作', '含 1 支主片、2 支短视频及全部原始素材交付', '项', 1, 12800.00)],
    '星幕文化传媒（上海）有限公司', '中国工商银行上海徐汇支行', receipts.video,
  ))
  d = await decide(lisi, d, 'APPROVE', '市场推广计划已立项，同意按预算执行。', '部门负责人审批')
  d = await decide(finance, d, 'APPROVE', '供应商资质与报价单已核验。', '财务复核')
  assert(d.status === 'APPROVED', 'video request approved')
  const pay2 = await initiate(cashier, d.id)
  const failed2 = await waitFor('first attempt failure callback', () => detail(cashier, d.id), (r) => r.status === 'PAYMENT_FAILED')
  assert(failed2.value.payment.attemptNo === 1 && failed2.value.payment.failureCode === 'CHANNEL_BUSY', 'first attempt failed with CHANNEL_BUSY')
  const retried2 = await api(`/payments/${pay2.paymentNo}/retry`, { method: 'POST', token: cashier })
  assert(retried2.attemptNo === 2 && retried2.status === 'PROCESSING', 'retry increments attempt to 2')
  const paid2 = await waitFor('retry success callback', () => detail(cashier, d.id), (r) => r.status === 'PAID')
  assert(paid2.value.payment.attemptNo === 2, 'paid on second attempt')
  record('failed->retry->paid', d, 'PAID', `${pay2.paymentNo}, attempts 2/3`)

  // ---------------------------------------------------------------------------
  // 3. Lost callback (account suffix 7777) recovered by the scheduled active reconciliation job.
  // ---------------------------------------------------------------------------
  console.log('\n[3] Lost callback (account ending 7777) -> scheduled active reconciliation')
  d = await createAndSubmit(zhangsan, draft(
    '数据安全合规咨询服务采购',
    '为满足年度等级保护测评要求，采购第三方数据安全合规咨询服务，梳理权限模型、审计留存与数据流转风险。',
    [item('数据安全合规咨询服务', '等保测评前差距分析、整改建议与复核，共 30 人天', '项', 1, 18000.00)],
    '安衡数据咨询（杭州）有限公司', '中国建设银行杭州滨江支行', receipts.compliance,
  ))
  d = await decide(lisi, d, 'APPROVE', '合规整改为年度必须事项，同意。', '部门负责人审批')
  d = await decide(finance, d, 'APPROVE', '服务内容与合同一致，预算内通过。', '财务复核')
  const pay3 = await initiate(cashier, d.id)
  await sleep(2300)
  const stillPaying = await detail(cashier, d.id)
  if (stillPaying.status === 'PAYING') {
    console.log('  callback intentionally suppressed; waiting for scheduled reconciliation to discover SUCCESS...')
  }
  const paid3 = await waitFor('scheduled reconciliation to recover', () => detail(cashier, d.id), (r) => r.status === 'PAID', 35000)
  assert(paid3.value.payment.attemptNo === 1 && paid3.value.payment.status === 'SUCCESS', 'reconciled payment success on attempt 1')
  const recoveredBy = paid3.value.timeline.find((e) => e.action === 'PAYMENT_SUCCESS')?.actorName || ''
  record('lost callback/reconciled', d, 'PAID', `${pay3.paymentNo}, recovered in ${paid3.elapsedMs}ms by ${recoveredBy}`)

  // ---------------------------------------------------------------------------
  // 4. Permanent failure simulated by suffix 9999. Leave it in PAYMENT_FAILED for the payment UI demo.
  // ---------------------------------------------------------------------------
  console.log('\n[4] Permanent failure simulation (account ending 9999), left failed for demo retry')
  d = await createAndSubmit(zhangsan, draft(
    '客服坐席降噪耳机采购',
    '客服团队扩编后新增 4 个坐席，需要采购带麦克风的降噪耳机，改善通话质量并降低办公区噪声干扰。',
    [item('客服坐席降噪耳机', '头戴式，双麦克风降噪，USB 接口', '副', 4, 700.00)],
    '声联办公设备有限公司', '中国银行上海浦东支行', receipts.headsets,
  ))
  assert(d.totalAmount === 2800, 'small-amount request total 2800')
  assert(d.ruleSnapshot?.ruleName === '日常小额采购' && d.ruleSnapshot.nodes.length === 1, 'matched single-node small rule')
  d = await decide(lisi, d, 'APPROVE', '客服扩编所需，同意采购。', '部门负责人审批')
  const pay4 = await initiate(cashier, d.id)
  const failed4 = await waitFor('permanent failure callback', () => detail(cashier, d.id), (r) => r.status === 'PAYMENT_FAILED')
  assert(failed4.value.payment.failureCode === 'ACCOUNT_INVALID' && failed4.value.payment.attemptNo === 1, 'permanent failure attempt 1')
  record('payment failed (demo retry)', d, 'PAYMENT_FAILED', `${pay4.paymentNo}, ${failed4.value.payment.failureCode}`)

  // ---------------------------------------------------------------------------
  // 5. Return -> edit -> resubmit round 2 with a different rule -> approve -> awaits cashier.
  // ---------------------------------------------------------------------------
  console.log('\n[5] Return for changes -> edit -> resubmit round 2 (small rule) -> approved, awaiting payment')
  d = await createAndSubmit(zhangsan, draft(
    '年度团队建设与培训服务采购',
    '部门年度团队建设与专业培训，包含一整天的领导力工作坊与跨团队协作培训。',
    [item('团队建设与培训服务', '含场地、讲师、培训材料与茶歇，按 40 人计', '场', 1, 6800.00)],
    '知行企业管理咨询（上海）有限公司', '交通银行上海陆家嘴支行', receipts.cloud,
  ))
  d = await decide(lisi, d, 'RETURN', '请补充参训人数与课程安排，并重新核实预算。', '部门负责人审批')
  assert(d.status === 'RETURNED', 'request returned')
  const returnedVersion = d.version
  const revisedPayload = draft(
    '年度团队建设与培训服务采购',
    '部门年度团队建设与专业培训，参训 32 人，压缩为一天内部工作坊，由内部讲师与外部教练联合交付，已重新核实预算。',
    [item('团队建设与培训服务', '为期 1 天的领导力工作坊，含内部场地与培训材料，共 32 人', '场', 1, 3200.00)],
    '知行企业管理咨询（上海）有限公司', '交通银行上海陆家嘴支行', receipts.cloud,
  )
  d = await api(`/requests/${d.id}`, { method: 'PUT', token: zhangsan, body: { ...revisedPayload, version: returnedVersion } })
  assert(d.status === 'RETURNED' && d.totalAmount === 3200, 'edited returned request total 3200')
  d = await api(`/requests/${d.id}/submit`, { method: 'POST', token: zhangsan, body: { version: d.version } })
  assert(d.status === 'PENDING_APPROVAL' && d.submissionRound === 2, 'resubmitted as round 2')
  assert(d.ruleSnapshot?.ruleName === '日常小额采购' && d.tasks.length === 3, 'round 2 matches small rule; old tasks retained')
  d = await decide(lisi, d, 'APPROVE', '已补充人数与课程安排，预算调整合理，同意。', '部门负责人审批')
  assert(d.status === 'APPROVED' && d.approvalRecords.length === 2, 'approved after return/edit/resubmit; two approval records retained')
  // allowedActions depend on the viewer's role; re-read the approved request as the cashier.
  const approvedForCashier = await detail(cashier, d.id)
  assert(approvedForCashier.allowedActions.includes('PAY'), 'cashier can initiate payment on approved request')
  record('returned->resubmitted->approved', d, 'APPROVED', 'round 1 RETURN, round 2 APPROVE; awaiting cashier')

  // ---------------------------------------------------------------------------
  // 6. Pending tasks at three different approval roles (for role-based approval-center demo).
  // ---------------------------------------------------------------------------
  console.log('\n[6] Large requests pending at three approval roles')
  const pendingManager = await createAndSubmit(zhangsan, draft(
    '年度云资源续费与安全加固服务',
    '核心业务集群年度云资源续费，并采购一次云安全基线加固与渗透测试复测服务，保障下一年度生产环境稳定运行。',
    [
      item('生产环境云资源年度续费', '应用集群与数据库集群，24 核 96G 规格，续费 12 个月', '年', 1, 58800.00),
      item('云安全基线加固与复测', '含一名安全工程师 5 人天及复测报告', '项', 1, 10000.00),
    ],
    '云启科技（上海）有限公司', '招商银行上海张江支行', receipts.cloud,
  ))
  assert(pendingManager.status === 'PENDING_APPROVAL' && pendingManager.ruleSnapshot.nodes.length === 3 && pendingManager.currentNodeName === '部门负责人审批', 'major request starts at department manager with 3 nodes')
  record('pending: dept manager', pendingManager, 'PENDING_APPROVAL', 'waiting for 李四')

  let pendingReviewer = await createAndSubmit(wangwu, draft(
    '市场品牌升级全案策划服务',
    '围绕新一代产品发布，采购品牌定位梳理、视觉识别升级与年度传播策略全案策划服务，覆盖市场部与产品部联合需求。',
    [item('品牌升级全案策划服务', '品牌策略、VI 升级、传播规划及 3 次提案汇报', '项', 1, 58000.00)],
    '蓝色光标数字营销机构', '招商银行北京朝阳支行', receipts.cloud,
  ))
  pendingReviewer = await decide(lisi, pendingReviewer, 'APPROVE', '品牌升级已纳入年度市场计划，同意推进。', '部门负责人审批')
  assert(pendingReviewer.currentNodeName === '财务复核', 'market request now waits for finance reviewer')
  record('pending: finance reviewer', pendingReviewer, 'PENDING_APPROVAL', 'waiting for 陈静')

  let pendingFinanceMgr = await createAndSubmit(zhangsan, draft(
    '研发效能平台年度订阅采购',
    '研发团队持续集成与代码质量平台年度订阅，覆盖 60 名研发人员，包含代码扫描、流水线加速与制品仓库高级能力。',
    [item('研发效能平台企业版年度订阅', '60 人席位，含代码质量、CI 加速、制品库与技术支持', '年', 1, 52800.00)],
    '极狐智联科技有限公司', '中国建设银行北京中关村支行', receipts.cloud,
  ))
  pendingFinanceMgr = await decide(lisi, pendingFinanceMgr, 'APPROVE', '研发效能提升项目，同意订阅。', '部门负责人审批')
  pendingFinanceMgr = await decide(finance, pendingFinanceMgr, 'APPROVE', '合同与服务清单完整，复核通过，提交财务负责人终审。', '财务复核')
  assert(pendingFinanceMgr.currentNodeName === '财务负责人审批', 'request now waits for finance manager final approval')
  record('pending: finance manager', pendingFinanceMgr, 'PENDING_APPROVAL', 'waiting for 周明')

  // ---------------------------------------------------------------------------
  // 7. Returned request left editable for the applicant.
  // ---------------------------------------------------------------------------
  console.log('\n[7] Returned request with comment, left for the applicant to revise')
  let returned = await createAndSubmit(wangwu, draft(
    '市场部客户拜访差旅行程安排',
    '拜访华东区三家重点渠道客户，申请市内交通、住宿与客户接待费用预支。',
    [item('客户拜访差旅预支', '3 天 2 晚，含高铁、住宿与市内交通', '项', 1, 3600.00)],
    '上海经纬商务旅行服务有限公司', '中国光大银行上海分行', receipts.cloud,
  ))
  returned = await decide(lisi, returned, 'RETURN', '请补充拜访客户名单与具体行程安排，并说明同行人员。', '部门负责人审批')
  assert(returned.status === 'RETURNED', 'travel request returned')
  record('returned (awaiting applicant)', returned, 'RETURNED', 'applicant 王五 can edit and resubmit')

  // ---------------------------------------------------------------------------
  // 8. Rejected request left as terminal example.
  // ---------------------------------------------------------------------------
  console.log('\n[8] Rejected request with terminal state')
  let rejected = await createAndSubmit(zhangsan, draft(
    '办公室绿植租摆服务',
    '为办公区前台与公共休息区采购绿植租摆与月度养护服务，缓解办公空间单调并提升来访体验。',
    [item('绿植租摆与养护服务', '大型绿植 12 盆、小型盆栽 20 盆，含月度养护', '半年', 1, 4500.00)],
    '上海青禾园艺有限公司', '上海农商银行张江支行', receipts.cloud,
  ))
  rejected = await decide(lisi, rejected, 'REJECT', '公共区域已有绿植，本年度行政预算优先保障办公必需品，暂不采购。', '部门负责人审批')
  assert(rejected.status === 'REJECTED' && rejected.allowedActions.length === 0, 'rejected request is terminal')
  record('rejected (terminal)', rejected, 'REJECTED', 'no further actions')

  // ---------------------------------------------------------------------------
  // 9. Draft left editable for zhangsan.
  // ---------------------------------------------------------------------------
  console.log('\n[9] Draft left editable for zhangsan')
  let draftSaved = await createDraft(zhangsan, draft(
    '研发部季度技术书籍采购',
    '为团队采购架构设计、数据库索引与分布式系统方向的纸质技术书籍，放入部门共享书架供成员借阅。',
    [
      item('《数据密集型应用系统设计》', '中文版，精装', '本', 2, 128.00),
      item('《数据库系统内幕》', '中文版', '本', 2, 109.00),
      item('《分布式系统模式》', '中文版', '本', 2, 89.00),
    ],
    '博文图书专营店', '招商银行武汉光谷支行', receipts.cloud,
  ))
  assert(draftSaved.status === 'DRAFT' && draftSaved.totalAmount === 652 && draftSaved.allowedActions.includes('SUBMIT'), 'draft total 652 and can be submitted')
  record('draft (editable)', draftSaved, 'DRAFT', 'zhangsan can edit and submit')

  // ---------------------------------------------------------------------------
  // Cross-role assertions: todo counts, payment queue, audit, RBAC, rules.
  // ---------------------------------------------------------------------------
  console.log('\n[10] Verifying role queues, audit trail and rule snapshot isolation')
  const [todoManager, todoReviewer, todoFinanceMgr] = await Promise.all([
    api('/approvals/todo?page=1&size=50', { token: lisi }),
    api('/approvals/todo?page=1&size=50', { token: finance }),
    api('/approvals/todo?page=1&size=50', { token: financeMgr }),
  ])
  const hasTodo = (page, requestId) => page.items.some((task) => task.requestId === requestId)
  assert(hasTodo(todoManager, pendingManager.id), 'lisi sees the pending major request')
  assert(hasTodo(todoReviewer, pendingReviewer.id), 'finance reviewer sees request at finance review')
  assert(hasTodo(todoFinanceMgr, pendingFinanceMgr.id), 'finance manager sees request at final approval')
  assert(!hasTodo(todoReviewer, pendingManager.id), 'finance reviewer cannot see future-node task before department approval')
  console.log(`  todo queues: 李四=${todoManager.total}, 陈静=${todoReviewer.total}, 周明=${todoFinanceMgr.total}`)

  const paymentStage = async (status) => api(`/payments?page=1&size=50${status ? `&status=${status}` : ''}`, { token: cashier })
  const approvedQueue = await paymentStage('APPROVED')
  const failedQueue = await paymentStage('PAYMENT_FAILED')
  const paidQueue = await paymentStage('PAID')
  assert(approvedQueue.items.some((r) => r.requestId === d?.id || r.title === '年度团队建设与培训服务采购'), 'approved request visible to cashier')
  assert(failedQueue.items.some((r) => r.requestId === failed4.value.id), 'permanent failure visible in payment queue')
  assert(paidQueue.total >= 3, 'three paid requests visible to cashier')
  console.log(`  payment queue: 待发起=${approvedQueue.total}, 付款失败=${failedQueue.total}, 已付款=${paidQueue.total}`)

  const paidDetail = await detail(admin ?? zhangsan, paid1.value.id)
  const actions = paidDetail.timeline.map((entry) => entry.action)
  for (const expected of ['REQUEST_CREATED', 'APPROVAL_APPROVED', 'PAYMENT_INITIATED', 'PAYMENT_SUCCESS']) {
    assert(actions.includes(expected), `audit trail contains ${expected}`)
  }

  let rbacDenied = false
  try {
    await api('/approval-rules', { token: zhangsan })
  } catch (error) {
    rbacDenied = error.status === 403
  }
  assert(rbacDenied, 'employee cannot read approval rules (403)')
  const rules = await api('/approval-rules', { token: admin })
  assert(rules.length >= 3 && rules.some((r) => r.name === '重大采购审批' && r.nodes.length === 3), 'admin reads three seeded rules')
  console.log('  RBAC (employee -> rules = 403), admin rules list, and audit trail checks OK')

  console.log('\n============================================================')
  console.log('ProcureFlow E2E smoke PASSED. Demo data now in database:')
  console.log('============================================================')
  for (const entry of created) {
    console.log(`- [${entry.label}] ${entry.title} | ${entry.requestNo} | ${entry.status}${entry.note ? ` | ${entry.note}` : ''}`)
  }
  console.log(`\nOpen the UI: ${BASE}`)
  console.log(`Demo accounts (password ${PASSWORD}): zhangsan / wangwu / lisi / finance / finance_mgr / cashier / admin`)
}

main().catch((error) => {
  console.error('\nE2E smoke FAILED:', error.message)
  if (error.stack) console.error(error.stack.split('\n').slice(1, 4).join('\n'))
  process.exitCode = 1
})
