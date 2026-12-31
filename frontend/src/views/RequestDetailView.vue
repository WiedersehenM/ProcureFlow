<template>
  <div class="pf-page detail-page">
    <a-button type="link" class="back-link" @click="router.push({ name: 'requests' })"><ArrowLeftOutlined /> 返回我的申请</a-button>

    <a-result v-if="error" status="warning" title="无法查看这份申请" :sub-title="error">
      <template #extra>
        <a-button type="primary" @click="router.push({ name: 'requests' })">返回我的申请</a-button>
        <a-button @click="router.push({ name: 'dashboard' })">回到工作台</a-button>
      </template>
    </a-result>

    <a-spin v-else :spinning="loading">
      <div v-if="detail" class="detail-content">
        <section class="detail-hero pf-card">
          <div class="hero-main">
            <div class="hero-tags">
              <span class="status-banner" :class="`tone-${statusMeta(detail.status).tone}`"><i></i>{{ statusMeta(detail.status).label }}</span>
              <span class="pf-code pf-mono">{{ detail.requestNo }}</span>
              <span v-if="detail.submissionRound > 0" class="round-chip">第 {{ detail.submissionRound }} 轮审批</span>
            </div>
            <h1 class="detail-title">{{ detail.title }}</h1>
            <div class="hero-meta">
              <span><UserOutlined />{{ detail.applicantName }}（{{ detail.applicantUsername }}）</span>
              <span><ApartmentOutlined />{{ detail.departmentName }}</span>
              <span><ClockCircleOutlined />提交于 {{ formatDateTime(detail.submittedAt) }}</span>
            </div>
          </div>
          <div class="hero-side">
            <div class="amount-caption">申请金额</div>
            <div class="hero-amount">{{ formatMoney(detail.totalAmount) }}</div>
            <div v-if="actionButtons.length > 0" class="hero-actions">
              <a-button
                v-for="btn in actionButtons"
                :key="btn.action"
                :type="btn.type"
                :danger="btn.danger"
                :loading="actionLoading === btn.action"
                :disabled="Boolean(actionLoading) && actionLoading !== btn.action"
                class="action-btn"
                @click="onAction(btn.action)"
              >
                <component :is="btn.icon" /> {{ btn.label }}
              </a-button>
            </div>
          </div>
        </section>

        <a-alert
          v-if="detail.status === 'RETURNED'"
          type="warning"
          show-icon
          class="return-banner"
          message="申请已被退回申请人修改"
          :description="returnedSummary"
        />
        <a-alert
          v-if="detail.status === 'REJECTED'"
          type="error"
          show-icon
          class="return-banner"
          message="申请已被驳回，流程终止"
          :description="rejectedSummary"
        />

        <div class="detail-grid">
          <div class="main-col">
            <section class="pf-card pf-card-pad items-card">
              <div class="pf-section-head">
                <h3 class="pf-section-title">采购明细</h3>
                <span class="pf-section-hint">共 {{ detail.items.length }} 项</span>
              </div>
              <div class="items-table-wrap">
                <a-table :columns="itemColumns" :data-source="detail.items" :pagination="false" row-key="id" size="middle">
                  <template #bodyCell="{ column, record, index }">
                    <template v-if="column.key === 'index'"><span class="line-no">{{ String(index + 1).padStart(2, '0') }}</span></template>
                    <template v-else-if="column.key === 'item'">
                      <div class="item-name">{{ record.itemName }}</div>
                      <div v-if="record.specification" class="item-spec">{{ record.specification }}</div>
                    </template>
                    <template v-else-if="column.key === 'quantity'"><span class="pf-mono">{{ formatQuantity(record.quantity) }}</span></template>
                    <template v-else-if="column.key === 'unitPrice'"><span class="pf-money">{{ formatMoney(record.unitPrice) }}</span></template>
                    <template v-else-if="column.key === 'subtotal'"><span class="pf-money subtotal">{{ formatMoney(record.subtotal) }}</span></template>
                  </template>
                </a-table>
              </div>
              <div class="items-total-row">
                <span class="muted">以上金额由系统按数量 × 单价核算</span>
                <div class="grand-total"><span>申请合计</span><strong>{{ formatMoney(detail.totalAmount) }}</strong></div>
              </div>
            </section>

            <section class="pf-card pf-card-pad purpose-card">
              <div class="pf-section-head">
                <h3 class="pf-section-title">采购用途与申请说明</h3>
                <span class="pf-section-hint">创建于 {{ formatDateTime(detail.createdAt) }}</span>
              </div>
              <div class="purpose-text">{{ detail.purpose || '申请人暂未填写采购用途说明。' }}</div>
            </section>

            <section class="pf-card pf-card-pad timeline-card">
              <div class="pf-section-head">
                <h3 class="pf-section-title">全链路时间线</h3>
                <span class="pf-section-hint">{{ detail.timeline.length }} 条审计记录</span>
              </div>
              <div v-if="detail.timeline.length > 0" class="timeline-list">
                <div v-for="(log, index) in detail.timeline" :key="log.id" class="timeline-item">
                  <div class="timeline-rail">
                    <div class="timeline-dot" :class="`tone-${timelineMeta(log.action).tone}`"><component :is="timelineMeta(log.action).icon" /></div>
                    <div v-if="index < detail.timeline.length - 1" class="timeline-line"></div>
                  </div>
                  <div class="timeline-body">
                    <div class="timeline-head">
                      <div class="timeline-title-wrap">
                        <span class="timeline-action">{{ actionLabel(log.action) }}</span>
                        <span class="timeline-actor">{{ log.actorName }}<template v-if="log.actorRole"> · {{ formatActorRole(log.actorRole) }}</template></span>
                      </div>
                      <span class="timeline-time">{{ formatDateTime(log.createdAt) }}</span>
                    </div>
                    <div class="timeline-detail">{{ log.detail }}</div>
                    <div v-if="log.traceId" class="timeline-trace pf-mono">trace {{ log.traceId }}</div>
                  </div>
                </div>
              </div>
              <div v-else class="pf-muted">暂无审计记录</div>
            </section>
          </div>

          <aside class="side-col">
            <section class="pf-card pf-card-pad flow-card">
              <div class="pf-section-head">
                <h3 class="pf-section-title">审批流程</h3>
                <span v-if="detail.ruleSnapshot" class="version-pill">规则 v{{ detail.ruleSnapshot.ruleVersion }}</span>
              </div>
              <template v-if="detail.ruleSnapshot">
                <div class="rule-source">
                  <span class="rule-source-icon"><ApartmentOutlined /></span>
                  <div><div class="rule-source-label">命中审批规则</div><div class="rule-source-name">{{ detail.ruleSnapshot.ruleName }}</div></div>
                </div>
                <div class="flow-steps">
                  <div v-for="node in sortedNodes" :key="node.nodeOrder" class="flow-node" :class="`state-${nodeState(node).cls}`">
                    <div class="node-rail">
                      <div class="node-marker"><component :is="nodeState(node).icon" /></div>
                      <div v-if="node.nodeOrder !== lastNodeOrder" class="node-line"></div>
                    </div>
                    <div class="node-body">
                      <div class="node-title-row">
                        <span class="node-title">{{ node.nodeName }}</span>
                        <span class="node-order">节点 {{ node.nodeOrder }}</span>
                      </div>
                      <div class="node-role">{{ roleLabel(node.approverRole) }} · {{ nodeState(node).desc }}</div>
                      <div v-if="nodeState(node).comment" class="node-comment">“{{ nodeState(node).comment }}”</div>
                    </div>
                  </div>
                </div>
                <div class="snapshot-note"><SafetyOutlined /> 提交时已固化流程快照，管理员后续修改规则不会影响本轮审批。</div>
              </template>
              <div v-else class="flow-empty">
                <div class="flow-empty-icon"><ApartmentOutlined /></div>
                <div>尚未提交审批</div>
                <span>提交后将根据申请部门与金额自动匹配审批规则。</span>
              </div>
            </section>

            <section class="pf-card pf-card-pad info-card">
              <div class="pf-section-head">
                <h3 class="pf-section-title">收款信息</h3>
                <SafetyCertificateOutlined class="shield-icon" />
              </div>
              <dl class="info-list">
                <div><dt>收款方名称</dt><dd>{{ detail.payeeName || '未填写' }}</dd></div>
                <div><dt>开户行</dt><dd>{{ detail.payeeBank || '未填写' }}</dd></div>
                <div><dt>收款账号</dt><dd class="pf-mono">{{ maskAccount(detail.payeeAccount) }}</dd></div>
                <div><dt>结算币种</dt><dd>人民币 CNY</dd></div>
              </dl>
            </section>

            <section v-if="detail.payment" class="pf-card payment-card">
              <div class="payment-head">
                <div class="pf-section-head">
                  <h3 class="pf-section-title">付款回执</h3>
                </div>
                <span class="payment-badge" :class="`pay-${detail.payment.status.toLowerCase()}`"><i></i>{{ PAYMENT_STATUS_META[detail.payment.status]?.label }}</span>
              </div>
              <div class="payment-body">
                <div class="payment-amount">{{ formatMoney(detail.payment.amount) }}</div>
                <dl class="info-list payment-list">
                  <div><dt>付款单号</dt><dd class="pf-mono payment-no">{{ detail.payment.paymentNo }}</dd></div>
                  <div><dt>付款尝试</dt><dd>第 <strong>{{ detail.payment.attemptNo }}</strong> 次 / 最多 {{ detail.payment.maxAttempts }} 次</dd></div>
                  <div><dt>发起时间</dt><dd>{{ formatDateTime(detail.payment.createdAt) }}</dd></div>
                  <div v-if="detail.payment.failureCode"><dt>失败码</dt><dd class="pf-mono">{{ detail.payment.failureCode }}</dd></div>
                  <div v-if="detail.payment.completedAt"><dt>完成时间</dt><dd>{{ formatDateTime(detail.payment.completedAt) }}</dd></div>
                  <div v-if="detail.payment.lastCheckedAt"><dt>最近对账</dt><dd>{{ formatDateTime(detail.payment.lastCheckedAt) }}</dd></div>
                </dl>
                <a-alert v-if="detail.payment.failureReason" type="error" show-icon :message="detail.payment.failureReason" class="payment-alert" />
                <a-alert v-else-if="detail.payment.lastError" type="warning" show-icon :message="detail.payment.lastError" class="payment-alert" />
                <a-alert v-else-if="detail.payment.status === 'PROCESSING'" type="info" show-icon message="已向模拟支付网关发起指令，等待异步回调；若回调丢失，系统将通过主动对账自动补偿。" class="payment-alert" />
                <a-alert v-else-if="detail.payment.status === 'SUCCESS'" type="success" show-icon message="付款成功回执已入账，采购申请闭环完成。" class="payment-alert" />
              </div>
            </section>
          </aside>
        </div>
      </div>
    </a-spin>

    <a-modal
      v-model:open="decisionOpen"
      :title="decisionTitle"
      :confirm-loading="decisionLoading"
      :ok-text="decisionOkText"
      :ok-button-props="decisionOkProps"
      :width="520"
      centered
      destroy-on-close
      @ok="submitDecision"
    >
      <div v-if="detail" class="decision-context">
        <div class="decision-title">{{ detail.title }}</div>
        <div class="decision-meta">{{ detail.requestNo }} · {{ detail.applicantName }} · {{ formatMoney(detail.totalAmount) }} · {{ detail.currentNodeName }}</div>
      </div>
      <a-radio-group v-model:value="decision.action" button-style="solid" class="decision-choice">
        <a-radio-button value="APPROVE"><CheckOutlined /> 同意</a-radio-button>
        <a-radio-button value="RETURN"><RollbackOutlined /> 退回修改</a-radio-button>
        <a-radio-button value="REJECT"><CloseOutlined /> 驳回申请</a-radio-button>
      </a-radio-group>
      <div class="decision-hint">{{ decisionHint }}</div>
      <a-textarea
        v-model:value="decision.comment"
        :rows="4"
        :maxlength="1000"
        show-count
        :placeholder="decisionPlaceholder"
      />
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Modal, message } from 'ant-design-vue'
import {
  ApartmentOutlined, ArrowLeftOutlined, AuditOutlined, CheckCircleFilled, CheckOutlined, CheckSquareOutlined,
  ClockCircleOutlined, CloseCircleFilled, CloseOutlined, EditOutlined, ExclamationCircleOutlined, FileTextOutlined,
  HistoryOutlined, MinusCircleOutlined, PlusCircleOutlined, ReloadOutlined, RollbackOutlined, SafetyCertificateOutlined,
  SafetyOutlined, SendOutlined, SyncOutlined, UserOutlined, WalletOutlined, WarningOutlined,
} from '@ant-design/icons-vue'
import { approvalApi, paymentApi, requestApi } from '@/api'
import { errorMessage } from '@/api/http'
import { useBadgeStore } from '@/stores/badges'
import type { RequestDetail, RuleNodeSnapshot } from '@/types'
import {
  AUDIT_ACTION_META, PAYMENT_STATUS_META, REQUEST_STATUS_META, TASK_STATUS_META, actionLabel, formatRoleList,
  roleLabel,
} from '@/utils/constants'
import { formatDateTime, formatMoney, maskAccount } from '@/utils/format'

type DecisionAction = 'APPROVE' | 'REJECT' | 'RETURN'

const route = useRoute()
const router = useRouter()
const badges = useBadgeStore()
const requestId = Number(route.params.id)
const detail = ref<RequestDetail | null>(null)
const loading = ref(true)
const error = ref('')
const actionLoading = ref('')
const decisionOpen = ref(false)
const decisionLoading = ref(false)
const decision = reactive<{ action: DecisionAction; comment: string }>({ action: 'APPROVE', comment: '' })

const itemColumns = [
  { title: '#', key: 'index', width: 54 },
  { title: '采购物品', key: 'item', dataIndex: 'itemName' },
  { title: '单位', key: 'unit', dataIndex: 'unit', width: 82 },
  { title: '数量', key: 'quantity', dataIndex: 'quantity', width: 105, align: 'right' as const },
  { title: '含税单价', key: 'unitPrice', dataIndex: 'unitPrice', width: 145, align: 'right' as const },
  { title: '小计', key: 'subtotal', dataIndex: 'subtotal', width: 145, align: 'right' as const },
]

const sortedNodes = computed<RuleNodeSnapshot[]>(() => {
  const nodes = detail.value?.ruleSnapshot?.nodes ? [...detail.value.ruleSnapshot.nodes] : []
  return nodes.sort((a, b) => a.nodeOrder - b.nodeOrder)
})
const lastNodeOrder = computed(() => sortedNodes.value[sortedNodes.value.length - 1]?.nodeOrder ?? 0)
const currentTask = computed(() => {
  const d = detail.value
  if (!d) return null
  return d.tasks.find((t) => t.roundNo === d.submissionRound && t.nodeOrder === d.currentNodeOrder && t.status === 'PENDING') ?? null
})
const latestReturn = computed(() => {
  const records = detail.value?.approvalRecords.filter((r) => r.action === 'RETURN') ?? []
  return records.length ? records[records.length - 1] : null
})
const latestReject = computed(() => {
  const records = detail.value?.approvalRecords.filter((r) => r.action === 'REJECT') ?? []
  return records.length ? records[records.length - 1] : null
})
const returnedSummary = computed(() => latestReturn.value
  ? `第 ${latestReturn.value.roundNo} 轮 · ${latestReturn.value.nodeName} · ${latestReturn.value.actorName}：${latestReturn.value.comment || '请修改后重新提交'}`
  : '请申请人修改后重新提交。')
const rejectedSummary = computed(() => latestReject.value
  ? `第 ${latestReject.value.roundNo} 轮 · ${latestReject.value.nodeName} · ${latestReject.value.actorName}：${latestReject.value.comment || '未填写意见'}`
  : '请查看审批记录。')

const statusMeta = (status: string) => REQUEST_STATUS_META[status] ?? { label: status, color: 'default', tone: 'default' as const }

const actionConfig: Record<string, { label: string; type: 'primary' | 'default' | 'dashed' | 'text' | 'link'; danger?: boolean; icon: unknown; primary?: boolean }> = {
  EDIT: { label: '编辑申请', type: 'default', icon: EditOutlined },
  SUBMIT: { label: '提交审批', type: 'primary', icon: SendOutlined, primary: true },
  RESUBMIT: { label: '重新提交审批', type: 'primary', icon: SendOutlined, primary: true },
  WITHDRAW: { label: '撤回申请', type: 'default', icon: RollbackOutlined },
  APPROVE: { label: '同意', type: 'primary', icon: CheckOutlined, primary: true },
  RETURN: { label: '退回修改', type: 'default', icon: RollbackOutlined },
  REJECT: { label: '驳回', type: 'default', danger: true, icon: CloseOutlined },
  PAY: { label: '发起付款', type: 'primary', icon: WalletOutlined, primary: true },
  RETRY: { label: '重试付款', type: 'primary', icon: ReloadOutlined, primary: true },
  SYNC: { label: '同步网关状态', type: 'default', icon: SyncOutlined },
}

const actionButtons = computed(() => {
  const raw = detail.value?.allowedActions ?? []
  return raw.filter((action) => actionConfig[action]).map((action) => {
    const cfg = actionConfig[action]
    let type = cfg.type
    if (action === 'EDIT' && raw.includes('RESUBMIT')) type = 'default'
    return { action, label: cfg.label, type, danger: cfg.danger, icon: cfg.icon }
  })
})

const decisionTitle = computed(() => `审批 · ${detail.value?.currentNodeName || '审批任务'}`)
const decisionOkText = computed(() => ({ APPROVE: '确认同意', RETURN: '确认退回', REJECT: '确认驳回' }[decision.action]))
const decisionOkProps = computed(() => ({ danger: decision.action === 'REJECT' }))
const decisionHint = computed(() => ({
  APPROVE: '同意后申请将流转至下一审批节点；若已是最后节点，申请将进入待付款。',
  RETURN: '退回后申请人可修改内容并重新提交，将开启新一轮审批，历史记录保留。',
  REJECT: '驳回后流程终止，申请人不能再修改或重新提交本申请。',
}[decision.action]))
const decisionPlaceholder = computed(() => ({
  APPROVE: '填写审批意见（选填），例如：预算内，同意采购',
  RETURN: '请说明需要补充或修改的内容（必填）',
  REJECT: '请说明驳回原因（必填）',
}[decision.action]))

const timelineIconMap: Record<string, { icon: unknown; tone: string }> = {
  REQUEST_CREATED: { icon: PlusCircleOutlined, tone: 'blue' },
  REQUEST_UPDATED: { icon: EditOutlined, tone: 'blue' },
  REQUEST_SUBMITTED: { icon: SendOutlined, tone: 'blue' },
  REQUEST_RESUBMITTED: { icon: SendOutlined, tone: 'blue' },
  REQUEST_WITHDRAWN: { icon: RollbackOutlined, tone: 'gray' },
  APPROVAL_APPROVED: { icon: CheckCircleFilled, tone: 'green' },
  APPROVAL_REJECTED: { icon: CloseCircleFilled, tone: 'red' },
  APPROVAL_RETURNED: { icon: ExclamationCircleOutlined, tone: 'orange' },
  PAYMENT_INITIATED: { icon: WalletOutlined, tone: 'purple' },
  PAYMENT_RETRY: { icon: ReloadOutlined, tone: 'purple' },
  PAYMENT_SUCCESS: { icon: CheckCircleFilled, tone: 'green' },
  PAYMENT_FAILED: { icon: CloseCircleFilled, tone: 'red' },
  PAYMENT_SYNC: { icon: SyncOutlined, tone: 'cyan' },
  PAYMENT_GATEWAY_ERROR: { icon: WarningOutlined, tone: 'orange' },
}

const nodeIcon = { done: CheckSquareOutlined, active: ClockCircleOutlined, reject: CloseCircleFilled, return: ExclamationCircleOutlined, cancelled: MinusCircleOutlined, wait: ClockCircleOutlined }

function timelineMeta(action: string) {
  return timelineIconMap[action] ?? { icon: HistoryOutlined, tone: AUDIT_ACTION_META[action]?.color === 'green' ? 'green' : 'blue' }
}

function formatActorRole(role: string | null): string {
  return formatRoleList(role) || '—'
}

function formatQuantity(value: number | string): string {
  return Number(value ?? 0).toLocaleString('zh-CN', { maximumFractionDigits: 3 })
}

function nodeState(node: RuleNodeSnapshot) {
  const d = detail.value
  if (!d) return { cls: 'wait', icon: nodeIcon.wait, desc: '', comment: '' }
  const task = d.tasks.find((t) => t.roundNo === d.submissionRound && t.nodeOrder === node.nodeOrder)
  const record = [...d.approvalRecords].reverse().find((r) => r.roundNo === d.submissionRound && r.nodeOrder === node.nodeOrder)
  const comment = record?.comment || task?.comment || ''
  if (task) {
    if (task.status === 'APPROVED') return { cls: 'done', icon: nodeIcon.done, desc: `${TASK_STATUS_META.APPROVED.label} · ${record?.actorName || '审批人'} · ${formatDateTime(task.actedAt)}`, comment }
    if (task.status === 'REJECTED') return { cls: 'reject', icon: nodeIcon.reject, desc: `${TASK_STATUS_META.REJECTED.label} · ${record?.actorName || '审批人'} · ${formatDateTime(task.actedAt)}`, comment }
    if (task.status === 'RETURNED') return { cls: 'return', icon: nodeIcon.return, desc: `${TASK_STATUS_META.RETURNED.label} · ${record?.actorName || '审批人'} · ${formatDateTime(task.actedAt)}`, comment }
    if (task.status === 'CANCELLED') return { cls: 'cancelled', icon: nodeIcon.cancelled, desc: '流程已终止或退回，本节点未执行', comment: '' }
    if (task.status === 'PENDING') {
      if (d.status === 'PENDING_APPROVAL' && d.currentNodeOrder === node.nodeOrder) {
        return { cls: 'active', icon: nodeIcon.active, desc: `当前节点 · 等待${roleLabel(node.approverRole)}处理`, comment: '' }
      }
      return { cls: 'wait', icon: nodeIcon.wait, desc: '等待前序节点完成', comment: '' }
    }
  }
  return { cls: 'wait', icon: nodeIcon.wait, desc: '尚未到达', comment: '' }
}

async function load(silent = false) {
  if (!silent) loading.value = true
  try {
    detail.value = await requestApi.detail(requestId)
    error.value = ''
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

function openDecision(action: DecisionAction) {
  decision.action = action
  decision.comment = ''
  decisionOpen.value = true
}

async function submitDecision() {
  if (!detail.value || !currentTask.value) {
    message.error('当前审批任务不存在，可能已被处理，请刷新页面')
    return
  }
  if ((decision.action === 'REJECT' || decision.action === 'RETURN') && !decision.comment.trim()) {
    message.warning(decision.action === 'REJECT' ? '驳回时必须填写审批意见' : '退回修改时必须填写审批意见')
    return
  }
  decisionLoading.value = true
  try {
    const result = await approvalApi.decide(currentTask.value.id, {
      action: decision.action,
      version: detail.value.version,
      comment: decision.comment.trim(),
    })
    detail.value = result
    decisionOpen.value = false
    message.success({ APPROVE: '已同意，流程继续推进', RETURN: '已退回申请人修改', REJECT: '已驳回该申请' }[decision.action])
    badges.refresh()
  } catch (e) {
    message.error(errorMessage(e))
    await load(true)
  } finally {
    decisionLoading.value = false
  }
}

function confirmAction(title: string, content: string, okText: string, onOk: () => Promise<void>, danger = false) {
  Modal.confirm({
    title,
    content,
    okText,
    cancelText: '取消',
    okType: danger ? 'danger' : 'primary',
    centered: true,
    async onOk() {
      try {
        await onOk()
      } catch (e) {
        message.error(errorMessage(e))
      }
    },
  })
}

async function onAction(action: string) {
  const d = detail.value
  if (!d || actionLoading.value) return
  if (action === 'EDIT') {
    router.push({ name: 'request-edit', params: { id: d.id } })
    return
  }
  if (action === 'APPROVE' || action === 'REJECT' || action === 'RETURN') {
    openDecision(action)
    return
  }
  if (action === 'SUBMIT') {
    confirmAction('提交审批', `确认提交「${d.title}」？提交后系统将按当前部门与金额匹配审批规则并固化流程快照。`, '确认提交', async () => {
      actionLoading.value = 'SUBMIT'
      try {
        detail.value = await requestApi.submit(d.id, d.version)
        message.success('采购申请已提交审批')
        badges.refresh()
      } finally {
        actionLoading.value = ''
      }
    })
    return
  }
  if (action === 'RESUBMIT') {
    confirmAction('重新提交审批', '重新提交将从第一个审批节点开启新一轮审批，本轮历史审批记录会完整保留。确认继续？', '重新提交', async () => {
      actionLoading.value = 'RESUBMIT'
      try {
        detail.value = await requestApi.submit(d.id, d.version)
        message.success('采购申请已重新提交审批')
        badges.refresh()
      } finally {
        actionLoading.value = ''
      }
    })
    return
  }
  if (action === 'WITHDRAW') {
    confirmAction('撤回报销申请', '撤回后当前审批流程将终止，尚未处理的审批任务会全部取消。确认撤回？', '确认撤回', async () => {
      actionLoading.value = 'WITHDRAW'
      try {
        detail.value = await requestApi.withdraw(d.id, d.version)
        message.success('采购申请已撤回')
        badges.refresh()
      } finally {
        actionLoading.value = ''
      }
    }, true)
    return
  }
  if (action === 'PAY') {
    confirmAction('发起对公付款', `确认向「${d.payeeName}」发起 ${formatMoney(d.totalAmount)} 的对公付款？付款指令将发送至模拟支付网关，付款结果以签名回调为准。`, '确认发起付款', async () => {
      actionLoading.value = 'PAY'
      try {
        const payment = await paymentApi.initiate(d.id)
        if (payment.lastError) message.warning('付款单已创建，但网关指令下发异常，系统将通过主动对账补偿')
        else message.success('付款指令已提交至支付网关，等待异步回调')
        await load(true)
        badges.refresh()
      } finally {
        actionLoading.value = ''
      }
    })
    return
  }
  if (action === 'RETRY' && d.payment) {
    const pay = d.payment
    confirmAction('重试付款', `将使用相同付款单号 ${pay.paymentNo} 发起第 ${pay.attemptNo + 1} 次尝试（最多 ${pay.maxAttempts} 次）。上次失败原因：${pay.failureReason || '未知'}。确认重试？`, '确认重试', async () => {
      actionLoading.value = 'RETRY'
      try {
        const payment = await paymentApi.retry(pay.paymentNo)
        if (payment.lastError) message.warning('重试记录已创建，但网关指令下发异常，系统将自动对账补偿')
        else message.success('重试付款指令已提交，等待异步回调')
        await load(true)
        badges.refresh()
      } finally {
        actionLoading.value = ''
      }
    })
    return
  }
  if (action === 'SYNC' && d.payment) {
    actionLoading.value = 'SYNC'
    try {
      const payment = await paymentApi.sync(d.payment.paymentNo)
      if (payment.status === 'SUCCESS') message.success('对账完成：网关确认付款成功')
      else if (payment.status === 'FAILED') message.warning('对账完成：网关返回付款失败，可查看失败原因')
      else message.info('已向支付网关查询，付款仍在处理中，请稍后同步')
      await load(true)
      badges.refresh()
    } catch (e) {
      message.error(errorMessage(e))
    } finally {
      actionLoading.value = ''
    }
  }
}

onMounted(() => load())
</script>

<style scoped>
.back-link {
  align-self: flex-start;
  padding: 0 !important;
  height: auto !important;
  margin-bottom: -10px;
  color: #6d7b95 !important;
  font-size: 13px;
}

.back-link:hover { color: #3156e8 !important; }

.detail-content {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.detail-hero {
  display: flex;
  align-items: stretch;
  justify-content: space-between;
  gap: 26px;
  padding: 26px 30px;
  position: relative;
  overflow: hidden;
  background:
    radial-gradient(circle at 97% 8%, rgba(86, 123, 255, 0.10), transparent 32%),
    #fff;
}

.hero-main {
  min-width: 0;
  flex: 1;
}

.hero-tags {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 9px;
}

.status-banner {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 11px;
  border-radius: 8px;
  font-size: 12.5px;
  font-weight: 620;
}

.status-banner i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: currentColor;
}

.status-banner.tone-processing { color: #3156e8; background: #edf2ff; }
.status-banner.tone-warning { color: #bf7608; background: #fff5e4; }
.status-banner.tone-error { color: #cf4444; background: #fdeeee; }
.status-banner.tone-success { color: #11845a; background: #e7f8f1; }
.status-banner.tone-info { color: #0c8c8d; background: #e6f8f8; }
.status-banner.tone-default { color: #62708a; background: #eff2f7; }

.round-chip {
  font-size: 11.5px;
  color: #7a86a1;
  background: #f5f7fb;
  border: 1px solid #eaeef6;
  padding: 3px 8px;
  border-radius: 6px;
}

.detail-title {
  margin: 14px 0 0;
  font-size: clamp(22px, 2.2vw, 28px);
  font-weight: 720;
  letter-spacing: -0.5px;
  line-height: 1.38;
  color: #11203c;
}

.hero-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 20px;
  margin-top: 14px;
  color: #7d8aa1;
  font-size: 12.5px;
}

.hero-meta span {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.hero-meta :deep(.anticon) { color: #9ba7bb; }

.hero-side {
  flex: 0 0 auto;
  min-width: 260px;
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  justify-content: center;
  padding-left: 28px;
  border-left: 1px dashed #e4e9f3;
}

.amount-caption {
  font-size: 12px;
  color: #7f8ba2;
  letter-spacing: 0.3px;
}

.hero-amount {
  margin-top: 4px;
  font-size: clamp(26px, 2.7vw, 34px);
  font-weight: 750;
  letter-spacing: -0.8px;
  color: #1b3eb8;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.hero-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 16px;
}

.action-btn {
  border-radius: 9px;
  height: 38px;
  font-weight: 550;
  box-shadow: none;
}

.return-banner {
  border-radius: 13px;
  padding: 11px 16px;
}

.detail-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 372px;
  gap: 18px;
  align-items: start;
}

.main-col,
.side-col {
  display: flex;
  flex-direction: column;
  gap: 18px;
  min-width: 0;
}

.items-card { padding-bottom: 16px; }

.items-table-wrap { overflow-x: auto; }

.items-card :deep(.ant-table) { min-width: 610px; }
.items-card :deep(.ant-table-thead > tr > th) { font-size: 12px; }
.items-card :deep(.ant-table-tbody > tr:last-child > td) { border-bottom: 1px solid #f0f2f7; }

.line-no {
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 11.5px;
  color: #9aa6bb;
}

.item-name {
  font-size: 13.5px;
  font-weight: 590;
  color: #233452;
  line-height: 1.45;
}

.item-spec {
  margin-top: 3px;
  font-size: 11.5px;
  color: #8a96ab;
  line-height: 1.55;
}

.subtotal {
  font-size: 13.5px;
  color: #1d3eae;
}

.items-total-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  padding-top: 15px;
}

.items-total-row .muted { font-size: 12px; color: #929db2; }

.grand-total {
  display: flex;
  align-items: baseline;
  gap: 12px;
}

.grand-total span { font-size: 12.5px; color: #74819a; }
.grand-total strong {
  font-size: 24px;
  font-weight: 750;
  color: #1b3eb8;
  letter-spacing: -0.5px;
  font-variant-numeric: tabular-nums;
}

.purpose-text {
  white-space: pre-wrap;
  font-size: 13.5px;
  line-height: 1.9;
  color: #4e5e79;
  background: #f8faff;
  border: 1px solid #edf1f8;
  border-radius: 12px;
  padding: 15px 17px;
}

.timeline-list {
  display: flex;
  flex-direction: column;
}

.timeline-item {
  display: flex;
  gap: 14px;
}

.timeline-rail {
  width: 32px;
  flex: 0 0 32px;
  display: flex;
  flex-direction: column;
  align-items: center;
}

.timeline-dot {
  width: 32px;
  height: 32px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 14px;
  flex: 0 0 32px;
  z-index: 1;
}

.timeline-dot.tone-blue { background: #eaf0ff; color: #3156e8; }
.timeline-dot.tone-green { background: #e7f8f1; color: #159a6b; }
.timeline-dot.tone-red { background: #fdeeee; color: #d84a4a; }
.timeline-dot.tone-orange { background: #fff4e3; color: #d48a10; }
.timeline-dot.tone-purple { background: #f1edff; color: #6d4de8; }
.timeline-dot.tone-cyan { background: #e4f7f7; color: #0d9292; }
.timeline-dot.tone-gray { background: #eff2f7; color: #66738d; }

.timeline-line {
  width: 2px;
  flex: 1;
  min-height: 20px;
  margin: 4px 0;
  background: linear-gradient(#dfe6f3, #eef2f8);
}

.timeline-body {
  flex: 1;
  min-width: 0;
  padding: 5px 0 22px;
}

.timeline-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.timeline-title-wrap {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 5px 9px;
}

.timeline-action {
  font-size: 13.5px;
  font-weight: 640;
  color: #233557;
}

.timeline-actor {
  font-size: 11.5px;
  color: #7d8aa2;
  background: #f5f7fb;
  padding: 2px 7px;
  border-radius: 5px;
}

.timeline-time {
  font-size: 11.5px;
  color: #95a0b4;
  white-space: nowrap;
  padding-top: 2px;
  font-variant-numeric: tabular-nums;
}

.timeline-detail {
  margin-top: 7px;
  font-size: 12.5px;
  line-height: 1.75;
  color: #63718b;
  word-break: break-word;
}

.timeline-trace {
  margin-top: 5px;
  font-size: 10.5px;
  color: #a5afc0;
}

.version-pill {
  font-size: 11px;
  color: #3156e8;
  background: #eef2ff;
  padding: 2px 8px;
  border-radius: 6px;
  font-weight: 600;
}

.rule-source {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 11px 12px;
  background: #f7f9fd;
  border: 1px solid #edf1f8;
  border-radius: 11px;
  margin-bottom: 18px;
}

.rule-source-icon {
  width: 30px;
  height: 30px;
  flex: 0 0 30px;
  border-radius: 9px;
  background: #e9efff;
  color: #3156e8;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 14px;
}

.rule-source-label { font-size: 10.5px; color: #8b97ad; }
.rule-source-name { font-size: 12.5px; color: #334668; font-weight: 610; margin-top: 2px; }

.flow-node {
  display: flex;
  gap: 11px;
}

.node-rail {
  width: 28px;
  flex: 0 0 28px;
  display: flex;
  flex-direction: column;
  align-items: center;
}

.node-marker {
  width: 28px;
  height: 28px;
  border-radius: 9px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  background: #f1f4f9;
  color: #96a2b5;
  z-index: 1;
  flex: 0 0 28px;
}

.node-line {
  width: 2px;
  flex: 1;
  min-height: 20px;
  margin: 3px 0;
  background: #e6ebf4;
}

.node-body {
  flex: 1;
  min-width: 0;
  padding-bottom: 20px;
}

.node-title-row {
  display: flex;
  align-items: center;
  gap: 7px;
  padding-top: 3px;
}

.node-title {
  font-size: 13px;
  font-weight: 620;
  color: #374864;
  line-height: 1.4;
}

.node-order {
  font-size: 10px;
  color: #9da8bb;
  background: #f5f7fb;
  padding: 1px 5px;
  border-radius: 4px;
}

.node-role {
  font-size: 11.5px;
  color: #8b97ad;
  line-height: 1.55;
  margin-top: 4px;
}

.node-comment {
  margin-top: 7px;
  font-size: 12px;
  line-height: 1.65;
  color: #67748c;
  background: #f8fafd;
  border-left: 2px solid #d9e2f2;
  padding: 6px 9px;
  border-radius: 0 7px 7px 0;
  word-break: break-word;
}

.flow-node.state-done .node-marker { background: #e7f8f1; color: #159a6b; }
.flow-node.state-done .node-line { background: #bfe8d7; }
.flow-node.state-done .node-title { color: #234b3e; }
.flow-node.state-active .node-marker { background: #3156e8; color: #fff; box-shadow: 0 5px 13px rgba(49, 86, 232, 0.3); }
.flow-node.state-active .node-title { color: #2444b7; }
.flow-node.state-active .node-role { color: #5570c9; font-weight: 540; }
.flow-node.state-reject .node-marker { background: #fdeeee; color: #d84a4a; }
.flow-node.state-reject .node-title { color: #b73c3c; }
.flow-node.state-return .node-marker { background: #fff4e3; color: #d48a10; }
.flow-node.state-return .node-title { color: #9a6710; }
.flow-node.state-cancelled .node-marker { background: #f1f3f7; color: #b0bac8; }
.flow-node.state-cancelled .node-title { color: #99a4b6; }

.snapshot-note {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  padding: 10px 11px;
  border-radius: 9px;
  background: #f8faff;
  border: 1px solid #edf1f8;
  color: #8995aa;
  font-size: 11px;
  line-height: 1.65;
}

.snapshot-note :deep(.anticon) { color: #6a82e6; margin-top: 3px; }

.flow-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  padding: 18px 10px 10px;
  font-size: 13px;
  font-weight: 580;
  color: #4c5d7a;
}

.flow-empty-icon {
  width: 46px;
  height: 46px;
  border-radius: 14px;
  background: #eef2ff;
  color: #637be6;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
  margin-bottom: 11px;
}

.flow-empty span {
  margin-top: 4px;
  font-size: 11.5px;
  font-weight: 400;
  color: #8d99ad;
  line-height: 1.6;
}

.shield-icon { color: #9fabbd; font-size: 17px; }

.info-list { margin: 0; display: flex; flex-direction: column; gap: 0; }

.info-list > div {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  padding: 10px 0;
  border-bottom: 1px dashed #edf0f6;
}

.info-list > div:first-child { padding-top: 0; }
.info-list > div:last-child { border-bottom: none; padding-bottom: 0; }

.info-list dt {
  flex: 0 0 auto;
  font-size: 12px;
  color: #8a96ab;
}

.info-list dd {
  margin: 0;
  text-align: right;
  font-size: 12.5px;
  color: #2b3e5f;
  font-weight: 540;
  line-height: 1.6;
  word-break: break-word;
}

.payment-card {
  overflow: hidden;
  background: linear-gradient(180deg, #fff 0%, #fbfcff 100%);
}

.payment-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 20px 24px 0;
}

.payment-head .pf-section-head { margin-bottom: 0; }

.payment-badge {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 11.5px;
  font-weight: 600;
  padding: 3px 8px;
  border-radius: 7px;
}

.payment-badge i { width: 6px; height: 6px; border-radius: 50%; background: currentColor; }
.payment-badge.pay-processing { color: #3156e8; background: #edf2ff; }
.payment-badge.pay-success { color: #11845a; background: #e7f8f1; }
.payment-badge.pay-failed { color: #cf4444; background: #fdeeee; }

.payment-body { padding: 10px 24px 22px; }

.payment-amount {
  font-size: 27px;
  font-weight: 750;
  color: #12233f;
  letter-spacing: -0.6px;
  font-variant-numeric: tabular-nums;
  margin-bottom: 12px;
}

.payment-no { font-size: 11.5px !important; }

.payment-alert {
  margin-top: 14px;
  border-radius: 9px;
  font-size: 12px;
  line-height: 1.65;
}

.decision-context {
  background: #f7f9fd;
  border: 1px solid #edf1f8;
  border-radius: 11px;
  padding: 12px 14px;
  margin-bottom: 16px;
}

.decision-title { font-size: 13.5px; font-weight: 630; color: #243655; }
.decision-meta { margin-top: 4px; font-size: 11.5px; color: #8693aa; line-height: 1.6; }

.decision-choice {
  display: flex !important;
  width: 100%;
  margin-bottom: 10px;
}

.decision-choice :deep(.ant-radio-button-wrapper) {
  flex: 1;
  text-align: center;
  height: 38px;
  line-height: 36px;
}

.decision-hint {
  font-size: 12px;
  color: #8a96ab;
  line-height: 1.65;
  margin-bottom: 10px;
}

@media (max-width: 1120px) {
  .detail-grid { grid-template-columns: 1fr; }
  .side-col { order: -1; display: grid; grid-template-columns: 1fr 1fr; align-items: start; }
  .side-col .payment-card { grid-column: 1 / -1; }
  .detail-hero { flex-wrap: wrap; }
  .hero-side {
    align-items: flex-start;
    padding-left: 0;
    border-left: none;
    flex: 1 1 100%;
    border-top: 1px dashed #e4e9f3;
    padding-top: 18px;
  }
  .hero-actions { justify-content: flex-start; }
}

@media (max-width: 760px) {
  .side-col { display: flex; }
  .detail-hero { padding: 22px 18px; }
  .hero-side { min-width: 0; }
  .timeline-time { font-size: 10.5px; }
  .back-link { margin-bottom: -4px; }
}
</style>
