<template>
  <div class="pf-page">
    <div class="pf-page-heading">
      <div>
        <h1 class="pf-page-title">审批中心</h1>
        <p class="pf-page-subtitle">只展示当前流转到你所在角色的任务，每次审批都留下清晰的意见与审计记录。</p>
      </div>
    </div>

    <section class="approval-summary">
      <div class="summary-card primary">
        <div class="summary-icon"><AuditOutlined /></div>
        <div class="summary-copy">
          <div class="summary-label">待我审批</div>
          <div class="summary-value">{{ badges.todoCount }}</div>
        </div>
        <div class="summary-hint">当前节点等待处理</div>
      </div>
      <div class="summary-card">
        <div class="summary-icon green"><CheckCircleOutlined /></div>
        <div class="summary-copy">
          <div class="summary-label">已处理</div>
          <div class="summary-value">{{ badges.processedCount }}</div>
        </div>
        <div class="summary-hint">我的历史审批记录</div>
      </div>
      <div class="summary-tip">
        <div class="tip-icon"><SafetyCertificateOutlined /></div>
        <div>
          <div class="tip-title">审批要点</div>
          <div class="tip-text">同意前请核对采购必要性、预算与收款信息；退回修改会开启新一轮审批，驳回会直接终止流程。</div>
        </div>
      </div>
    </section>

    <div class="pf-card pf-filter-bar">
      <a-input v-model:value="keyword" placeholder="搜索申请标题、编号或申请人" allow-clear style="width: 310px" @press-enter="search">
        <template #prefix><SearchOutlined class="search-icon" /></template>
      </a-input>
      <a-button type="primary" @click="search"><SearchOutlined /> 查询</a-button>
      <a-button @click="reset">重置</a-button>
      <div class="filter-spacer"></div>
      <span class="filter-note"><InfoCircleOutlined /> 仅展示流转顺序上当前待处理的任务</span>
    </div>

    <div class="pf-card pf-table-card approval-table-card">
      <a-tabs v-model:active-key="activeTab" class="approval-tabs" @change="onTabChange">
        <a-tab-pane key="todo">
          <template #tab><span class="tab-label"><FieldTimeOutlined /> 待我审批 <span v-if="badges.todoCount > 0" class="tab-count todo">{{ badges.todoCount }}</span></span></template>
        </a-tab-pane>
        <a-tab-pane key="history">
          <template #tab><span class="tab-label"><HistoryOutlined /> 已处理记录</span></template>
        </a-tab-pane>
      </a-tabs>
      <a-table :columns="columns" :data-source="rows" :loading="loading" :pagination="false" row-key="id" :scroll="{ x: 1060 }">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'request'">
            <div class="request-title pf-link" @click="viewRequest(record.requestId)">{{ record.title }}</div>
            <div class="request-sub"><span class="pf-mono">{{ record.requestNo }}</span><span class="dot-sep">·</span>第 {{ record.roundNo }} 轮审批</div>
          </template>
          <template v-else-if="column.key === 'applicant'">
            <div class="applicant-cell">
              <a-avatar :size="30" class="applicant-avatar">{{ String(record.applicantName || '?').slice(0, 1) }}</a-avatar>
              <div><div class="applicant-name">{{ record.applicantName }}</div><div class="applicant-dept">{{ record.departmentName }}</div></div>
            </div>
          </template>
          <template v-else-if="column.key === 'amount'">
            <span class="pf-money amount">{{ formatMoney(record.totalAmount) }}</span>
          </template>
          <template v-else-if="column.key === 'node'">
            <div class="node-name"><span class="node-dot"></span>{{ record.nodeName }}</div>
            <div class="node-role">{{ roleLabel(record.requiredRole) }}</div>
          </template>
          <template v-else-if="column.key === 'submittedAt'">
            <span class="time-text">{{ formatDateTime(record.submittedAt) }}</span>
          </template>
          <template v-else-if="column.key === 'result'">
            <a-tag :color="TASK_STATUS_META[record.taskStatus]?.color === 'default' ? undefined : TASK_STATUS_META[record.taskStatus]?.color" class="result-tag">
              {{ TASK_STATUS_META[record.taskStatus]?.label || record.taskStatus }}
            </a-tag>
          </template>
          <template v-else-if="column.key === 'comment'">
            <span class="comment-text" :title="record.comment">{{ record.comment || '未填写意见' }}</span>
          </template>
          <template v-else-if="column.key === 'actedAt'">
            <span class="time-text">{{ formatDateTime(record.actedAt) }}</span>
          </template>
          <template v-else-if="column.key === 'actions'">
            <a-space :size="2">
              <a-button type="link" size="small" @click="viewRequest(record.requestId)"><EyeOutlined /> 查看</a-button>
              <a-button v-if="activeTab === 'todo'" type="primary" size="small" :loading="openingTaskId === record.id" @click="openApprove(record)">
                去审批
              </a-button>
            </a-space>
          </template>
        </template>
        <template #emptyText>
          <div class="pf-empty">
            <div class="pf-empty-icon"><CheckCircleOutlined v-if="activeTab === 'todo'" /><HistoryOutlined v-else /></div>
            <div class="pf-empty-title">{{ activeTab === 'todo' ? (keyword ? '没有符合条件的待办' : '太棒了，待办已清空') : '还没有已处理记录' }}</div>
            <div class="pf-empty-desc">{{ activeTab === 'todo' ? '新的审批任务流转到你时会出现在这里。' : '完成审批后，你的处理结果与意见会保留在这里。' }}</div>
          </div>
        </template>
      </a-table>
      <a-pagination
        v-if="total > 0"
        :current="page"
        :page-size="size"
        :total="total"
        :show-size-changer="true"
        :page-size-options="['10', '20', '50']"
        :show-total="(t: number) => `共 ${t} 条`"
        @change="onPageChange"
      />
    </div>

    <a-modal
      v-model:open="decisionOpen"
      :title="`审批 · ${selectedTask?.nodeName || '审批任务'}`"
      :confirm-loading="decisionLoading"
      :ok-text="okText"
      :ok-button-props="{ danger: decision.action === 'REJECT' }"
      :width="520"
      centered
      destroy-on-close
      @ok="submitDecision"
    >
      <div v-if="selectedTask" class="decision-context">
        <div class="decision-title">{{ selectedTask.title }}</div>
        <div class="decision-meta">{{ selectedTask.requestNo }} · {{ selectedTask.applicantName }} · {{ selectedTask.departmentName }} · {{ formatMoney(selectedTask.totalAmount) }}</div>
      </div>
      <a-radio-group v-model:value="decision.action" button-style="solid" class="decision-choice">
        <a-radio-button value="APPROVE"><CheckOutlined /> 同意</a-radio-button>
        <a-radio-button value="RETURN"><RollbackOutlined /> 退回修改</a-radio-button>
        <a-radio-button value="REJECT"><CloseOutlined /> 驳回申请</a-radio-button>
      </a-radio-group>
      <div class="decision-hint">{{ decisionHint }}</div>
      <a-textarea v-model:value="decision.comment" :rows="4" :maxlength="1000" show-count :placeholder="decisionPlaceholder" />
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import {
  AuditOutlined, CheckCircleOutlined, CheckOutlined, CloseOutlined, EyeOutlined, FieldTimeOutlined,
  HistoryOutlined, InfoCircleOutlined, RollbackOutlined, SafetyCertificateOutlined, SearchOutlined,
} from '@ant-design/icons-vue'
import { approvalApi, requestApi } from '@/api'
import { errorMessage } from '@/api/http'
import { useBadgeStore } from '@/stores/badges'
import type { ApprovalTaskView } from '@/types'
import { TASK_STATUS_META, roleLabel } from '@/utils/constants'
import { formatDateTime, formatMoney } from '@/utils/format'

type DecisionAction = 'APPROVE' | 'REJECT' | 'RETURN'

const router = useRouter()
const badges = useBadgeStore()

const activeTab = ref<'todo' | 'history'>('todo')
const keyword = ref('')
const rows = ref<ApprovalTaskView[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const loading = ref(false)
const openingTaskId = ref<number | null>(null)

const decisionOpen = ref(false)
const decisionLoading = ref(false)
const selectedTask = ref<ApprovalTaskView | null>(null)
const requestVersion = ref(0)
const decision = reactive<{ action: DecisionAction; comment: string }>({ action: 'APPROVE', comment: '' })

const todoColumns = [
  { title: '采购申请', key: 'request', width: 300 },
  { title: '申请人 / 部门', key: 'applicant', width: 170 },
  { title: '申请金额', key: 'amount', width: 140, align: 'right' as const },
  { title: '当前待办节点', key: 'node', width: 180 },
  { title: '提交时间', key: 'submittedAt', width: 158 },
  { title: '操作', key: 'actions', width: 156, fixed: 'right' as const },
]
const historyColumns = [
  { title: '采购申请', key: 'request', width: 280 },
  { title: '申请人 / 部门', key: 'applicant', width: 160 },
  { title: '金额', key: 'amount', width: 130, align: 'right' as const },
  { title: '审批节点', key: 'node', width: 165 },
  { title: '处理结果', key: 'result', width: 104 },
  { title: '审批意见', key: 'comment', width: 210 },
  { title: '处理时间', key: 'actedAt', width: 155 },
  { title: '操作', key: 'actions', width: 88, fixed: 'right' as const },
]
const columns = computed(() => (activeTab.value === 'todo' ? todoColumns : historyColumns))

const okText = computed(() => ({ APPROVE: '确认同意', RETURN: '确认退回', REJECT: '确认驳回' }[decision.action]))
const decisionHint = computed(() => ({
  APPROVE: '同意后流转至下一审批节点；若当前是最后节点，申请将进入待付款，由出纳发起付款。',
  RETURN: '退回申请人修改后重新提交，会开启新一轮审批，历史记录保留。',
  REJECT: '驳回后流程终止，申请人不能再修改或重新提交本申请。',
}[decision.action]))
const decisionPlaceholder = computed(() => ({
  APPROVE: '填写审批意见（选填），例如：预算内，同意采购',
  RETURN: '请说明需要补充或修改的内容（必填）',
  REJECT: '请说明驳回原因（必填）',
}[decision.action]))

async function load() {
  loading.value = true
  try {
    const params: { page: number; size: number; keyword?: string } = { page: page.value, size: size.value }
    if (keyword.value.trim()) params.keyword = keyword.value.trim()
    const result = activeTab.value === 'todo' ? await approvalApi.todo(params) : await approvalApi.history(params)
    rows.value = result.items
    total.value = result.total
  } catch (e) {
    message.error(errorMessage(e))
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

function reset() {
  keyword.value = ''
  page.value = 1
  load()
}

function onTabChange() {
  page.value = 1
  rows.value = []
  load()
}

function onPageChange(nextPage: number, nextSize: number) {
  page.value = nextPage
  size.value = nextSize
  load()
}

function viewRequest(id: number) {
  router.push({ name: 'request-detail', params: { id } })
}

async function openApprove(task: ApprovalTaskView) {
  openingTaskId.value = task.id
  try {
    const detail = await requestApi.detail(task.requestId)
    const current = detail.tasks.find((t) => t.id === task.id)
    if (!current || detail.status !== 'PENDING_APPROVAL' || !detail.allowedActions.includes('APPROVE')) {
      message.info('该任务已不在当前审批节点，待办列表已刷新')
      await load()
      badges.refresh()
      return
    }
    selectedTask.value = task
    requestVersion.value = detail.version
    decision.action = 'APPROVE'
    decision.comment = ''
    decisionOpen.value = true
  } catch (e) {
    message.error(errorMessage(e))
  } finally {
    openingTaskId.value = null
  }
}

async function submitDecision() {
  if (!selectedTask.value) return
  if ((decision.action === 'REJECT' || decision.action === 'RETURN') && !decision.comment.trim()) {
    message.warning(decision.action === 'REJECT' ? '驳回时必须填写审批意见' : '退回修改时必须填写审批意见')
    return
  }
  decisionLoading.value = true
  try {
    await approvalApi.decide(selectedTask.value.id, {
      action: decision.action,
      version: requestVersion.value,
      comment: decision.comment.trim(),
    })
    decisionOpen.value = false
    message.success({ APPROVE: '已同意，流程继续推进', RETURN: '已退回申请人修改', REJECT: '已驳回该申请' }[decision.action])
    await load()
    badges.refresh()
  } catch (e) {
    message.error(errorMessage(e))
    decisionOpen.value = false
    await load()
    badges.refresh()
  } finally {
    decisionLoading.value = false
  }
}

onMounted(() => {
  load()
  badges.refresh()
})
</script>

<style scoped>
.approval-summary {
  display: grid;
  grid-template-columns: 230px 230px minmax(0, 1fr);
  gap: 16px;
}

.summary-card {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  padding: 18px 20px;
  border-radius: 16px;
  border: 1px solid var(--pf-line);
  background: #fff;
  box-shadow: var(--pf-shadow);
}

.summary-card.primary {
  background: linear-gradient(135deg, #162e6f, #2948b6);
  border-color: transparent;
  color: #fff;
  box-shadow: 0 14px 30px rgba(31, 61, 148, 0.22);
}

.summary-icon {
  width: 42px;
  height: 42px;
  flex: 0 0 42px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 19px;
  background: rgba(255, 255, 255, 0.14);
  color: #fff;
}

.summary-icon.green { background: #e7f8f1; color: #159a6b; }

.summary-copy { line-height: 1.2; }

.summary-label { font-size: 12px; color: #7e8aa1; }
.summary-card.primary .summary-label { color: rgba(214, 229, 255, 0.78); }

.summary-value {
  margin-top: 4px;
  font-size: 26px;
  font-weight: 730;
  letter-spacing: -0.4px;
  color: #182a4a;
  font-variant-numeric: tabular-nums;
}

.summary-card.primary .summary-value { color: #fff; }

.summary-hint {
  flex-basis: 100%;
  font-size: 11px;
  color: #909bb0;
  padding-left: 54px;
  margin-top: -8px;
}

.summary-card.primary .summary-hint { color: rgba(206, 224, 255, 0.62); }

.summary-tip {
  display: flex;
  align-items: center;
  gap: 13px;
  padding: 18px 20px;
  border-radius: 16px;
  border: 1px solid #e8e4fb;
  background: linear-gradient(135deg, #f8f6ff, #f2f6ff);
}

.tip-icon {
  width: 38px;
  height: 38px;
  flex: 0 0 38px;
  border-radius: 11px;
  background: #fff;
  color: #6d4de8;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 17px;
  box-shadow: 0 4px 10px rgba(92, 69, 200, 0.12);
}

.tip-title { font-size: 12.5px; font-weight: 640; color: #3d356d; }
.tip-text { margin-top: 3px; font-size: 11.5px; line-height: 1.65; color: #7d78a0; }

.search-icon { color: #94a0b5; }
.filter-spacer { flex: 1; }
.filter-note { display: inline-flex; align-items: center; gap: 5px; font-size: 11.5px; color: #8d98ac; }

.approval-table-card { overflow: hidden; }
.approval-tabs :deep(.ant-tabs-nav) { margin: 0; padding: 4px 20px 0; }
.approval-tabs :deep(.ant-tabs-nav::before) { border-bottom-color: #eef1f6; }
.approval-tabs :deep(.ant-tabs-tab) { padding: 15px 3px 13px; font-size: 13.5px; }
.approval-tabs :deep(.ant-tabs-content-holder) { display: none; }

.tab-label { display: inline-flex; align-items: center; gap: 6px; font-weight: 560; }
.tab-count {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 19px;
  height: 19px;
  padding: 0 6px;
  border-radius: 10px;
  font-size: 10.5px;
  font-weight: 700;
}
.tab-count.todo { color: #c24141; background: #fdeaea; }

.request-title { font-size: 13.5px; font-weight: 600; color: #223451; line-height: 1.5; }
.request-title:hover { color: #3156e8; }
.request-sub { display: flex; align-items: center; gap: 5px; margin-top: 4px; font-size: 11.5px; color: #8c97ac; }
.dot-sep { color: #c4ccda; }

.applicant-cell { display: flex; align-items: center; gap: 9px; }
.applicant-avatar {
  background: linear-gradient(135deg, #e8eeff, #dfe7ff) !important;
  color: #3156e8 !important;
  font-weight: 650;
  font-size: 12px;
  flex: 0 0 30px;
}
.applicant-name { font-size: 12.5px; font-weight: 580; color: #2c3e5d; line-height: 1.4; }
.applicant-dept { font-size: 11px; color: #8f9aaf; margin-top: 2px; }

.amount { font-size: 14px; color: #1e2f4e; }
.node-name { display: flex; align-items: center; gap: 6px; font-size: 12.5px; font-weight: 570; color: #2e4265; }
.node-dot { width: 6px; height: 6px; border-radius: 50%; background: #3156e8; box-shadow: 0 0 0 3px rgba(49, 86, 232, 0.13); }
.node-role { margin-top: 4px; padding-left: 12px; font-size: 11px; color: #8c98ad; }
.time-text { font-size: 12.5px; color: #52617c; white-space: nowrap; font-variant-numeric: tabular-nums; }
.result-tag { border-radius: 6px; font-weight: 570; }
.comment-text {
  display: block;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 12.5px;
  color: #5f6e88;
}

.decision-context {
  background: #f7f9fd;
  border: 1px solid #edf1f8;
  border-radius: 11px;
  padding: 12px 14px;
  margin-bottom: 16px;
}
.decision-title { font-size: 13.5px; font-weight: 630; color: #243655; }
.decision-meta { margin-top: 4px; font-size: 11.5px; color: #8693aa; line-height: 1.65; }
.decision-choice { display: flex !important; width: 100%; margin-bottom: 10px; }
.decision-choice :deep(.ant-radio-button-wrapper) { flex: 1; text-align: center; height: 38px; line-height: 36px; }
.decision-hint { font-size: 12px; color: #8a96ab; line-height: 1.65; margin-bottom: 10px; }

@media (max-width: 1180px) {
  .approval-summary { grid-template-columns: 1fr 1fr; }
  .summary-tip { grid-column: 1 / -1; }
}

@media (max-width: 640px) {
  .approval-summary { grid-template-columns: 1fr; }
  .summary-tip { grid-column: auto; }
  .filter-spacer, .filter-note { display: none; }
  .pf-filter-bar :deep(.ant-input-affix-wrapper) { width: 100% !important; }
}
</style>
