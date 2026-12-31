<template>
  <div class="pf-page">
    <div class="pf-page-heading">
      <div>
        <h1 class="pf-page-title">我的申请</h1>
        <p class="pf-page-subtitle">从草稿、审批到付款，每一笔申请的状态都尽在掌握。</p>
      </div>
      <a-button v-if="auth.hasPermission('REQUEST_CREATE')" type="primary" size="large" @click="router.push({ name: 'request-create' })">
        <PlusOutlined /> 新建采购申请
      </a-button>
    </div>

    <div class="pf-card overview-strip">
      <div class="overview-item" :class="{ active: filters.status === '' }" @click="quickFilter('')">
        <span class="overview-dot all"></span>
        <div>
          <div class="overview-label">全部申请</div>
          <div class="overview-value">{{ totalAll }}</div>
        </div>
      </div>
      <div class="overview-item" :class="{ active: filters.status === 'DRAFT' }" @click="quickFilter('DRAFT')">
        <span class="overview-dot draft"></span>
        <div>
          <div class="overview-label">草稿</div>
          <div class="overview-value">{{ counts.DRAFT }}</div>
        </div>
      </div>
      <div class="overview-item" :class="{ active: filters.status === 'PENDING_APPROVAL' }" @click="quickFilter('PENDING_APPROVAL')">
        <span class="overview-dot pending"></span>
        <div>
          <div class="overview-label">审批中</div>
          <div class="overview-value">{{ counts.PENDING_APPROVAL }}</div>
        </div>
      </div>
      <div class="overview-item" :class="{ active: filters.status === 'RETURNED' }" @click="quickFilter('RETURNED')">
        <span class="overview-dot returned"></span>
        <div>
          <div class="overview-label">待修改</div>
          <div class="overview-value">{{ counts.RETURNED }}</div>
        </div>
      </div>
      <div class="overview-item" :class="{ active: filters.status === 'APPROVED' || filters.status === 'PAYING' || filters.status === 'PAYMENT_FAILED' }" @click="quickFilter('APPROVED')">
        <span class="overview-dot approved"></span>
        <div>
          <div class="overview-label">待付款</div>
          <div class="overview-value">{{ counts.APPROVED }}</div>
        </div>
      </div>
      <div class="overview-item" :class="{ active: filters.status === 'PAID' }" @click="quickFilter('PAID')">
        <span class="overview-dot paid"></span>
        <div>
          <div class="overview-label">已付款</div>
          <div class="overview-value">{{ counts.PAID }}</div>
        </div>
      </div>
    </div>

    <div class="pf-card pf-filter-bar">
      <a-input
        v-model:value="filters.keyword"
        placeholder="搜索申请标题或编号"
        allow-clear
        style="width: 250px"
        @press-enter="search"
      >
        <template #prefix><SearchOutlined class="search-icon" /></template>
      </a-input>
      <a-select v-model:value="filters.status" placeholder="全部状态" allow-clear style="width: 156px" :options="statusOptions" />
      <a-range-picker v-model:value="filters.range" style="width: 270px" :placeholder="['开始日期', '结束日期']" />
      <a-button type="primary" @click="search"><SearchOutlined /> 查询</a-button>
      <a-button @click="reset">重置</a-button>
      <div class="filter-spacer"></div>
      <span class="filter-summary">共 <strong>{{ total }}</strong> 条申请</span>
    </div>

    <div class="pf-card pf-table-card">
      <a-table
        :columns="columns"
        :data-source="rows"
        :loading="loading"
        :pagination="false"
        row-key="id"
        :scroll="{ x: 1040 }"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'request'">
            <div class="request-cell">
              <div class="request-title pf-link" @click="goDetail(record.id)">{{ record.title }}</div>
              <div class="request-sub"><span class="pf-mono">{{ record.requestNo }}</span><span class="dot-sep">·</span>{{ record.departmentName }}</div>
            </div>
          </template>
          <template v-else-if="column.key === 'amount'">
            <span class="pf-money amount">{{ formatMoney(record.totalAmount) }}</span>
          </template>
          <template v-else-if="column.key === 'status'">
            <a-tag :color="tagColor(record.status)" class="status-tag">{{ REQUEST_STATUS_META[record.status]?.label || record.status }}</a-tag>
          </template>
          <template v-else-if="column.key === 'node'">
            <template v-if="record.currentNodeName">
              <span class="node-cell"><span class="node-pulse"></span>{{ record.currentNodeName }}</span>
              <div class="node-round">第 {{ record.submissionRound }} 轮审批</div>
            </template>
            <template v-else-if="record.status === 'RETURNED'">
              <span class="node-cell warning">等待修改后重新提交</span>
            </template>
            <template v-else-if="record.status === 'PAYMENT_FAILED'">
              <span class="node-cell danger">付款失败，等待重试</span>
            </template>
            <template v-else-if="record.status === 'APPROVED'">
              <span class="node-cell cyan">审批通过，待出纳付款</span>
            </template>
            <template v-else>
              <span class="pf-muted">—</span>
            </template>
          </template>
          <template v-else-if="column.key === 'updatedAt'">
            <div class="time-main">{{ formatDateTime(record.updatedAt) }}</div>
            <div class="time-sub">创建于 {{ formatDateTime(record.createdAt) }}</div>
          </template>
          <template v-else-if="column.key === 'actions'">
            <a-space :size="2">
              <a-button type="link" size="small" @click="goDetail(record.id)">查看</a-button>
              <a-button
                v-if="auth.hasPermission('REQUEST_CREATE') && (record.status === 'DRAFT' || record.status === 'RETURNED')"
                type="link"
                size="small"
                @click="router.push({ name: 'request-edit', params: { id: record.id } })"
              >
                {{ record.status === 'RETURNED' ? '修改并重提' : '继续编辑' }}
              </a-button>
            </a-space>
          </template>
        </template>
        <template #emptyText>
          <div class="pf-empty">
            <div class="pf-empty-icon"><FileSearchOutlined /></div>
            <div class="pf-empty-title">{{ hasActiveFilter ? '没有找到符合条件的申请' : '还没有采购申请' }}</div>
            <div class="pf-empty-desc">{{ hasActiveFilter ? '试试调整筛选条件或清空搜索关键词。' : '写下一笔清晰的采购需求，让审批与付款开始流转。' }}</div>
            <a-button v-if="hasActiveFilter" @click="reset">清空筛选</a-button>
            <a-button v-else-if="auth.hasPermission('REQUEST_CREATE')" type="primary" @click="router.push({ name: 'request-create' })">
              <PlusOutlined /> 新建采购申请
            </a-button>
          </div>
        </template>
      </a-table>
      <a-pagination
        v-if="total > 0"
        :current="page"
        :page-size="size"
        :total="total"
        :show-size-changer="true"
        :page-size-options="['5', '10', '20', '50']"
        :show-total="(t: number) => `共 ${t} 条`"
        @change="onPageChange"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import type { Dayjs } from 'dayjs'
import { message } from 'ant-design-vue'
import { FileSearchOutlined, PlusOutlined, SearchOutlined } from '@ant-design/icons-vue'
import { dashboardApi, requestApi } from '@/api'
import { errorMessage } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { useBadgeStore } from '@/stores/badges'
import type { RequestStatus, RequestSummary } from '@/types'
import { REQUEST_STATUS_META } from '@/utils/constants'
import { formatDateTime, formatMoney } from '@/utils/format'

const auth = useAuthStore()
const badges = useBadgeStore()
const router = useRouter()

const loading = ref(false)
const rows = ref<RequestSummary[]>([])
const total = ref(0)
const totalAll = ref(0)
const page = ref(1)
const size = ref(10)
const counts = reactive<Record<string, number>>({
  DRAFT: 0, PENDING_APPROVAL: 0, RETURNED: 0, REJECTED: 0, WITHDRAWN: 0, APPROVED: 0, PAYING: 0, PAYMENT_FAILED: 0, PAID: 0,
})
const filters = reactive({
  keyword: '',
  status: undefined as string | undefined,
  range: null as [Dayjs, Dayjs] | null,
})

const statusOptions = Object.entries(REQUEST_STATUS_META).map(([value, meta]) => ({ value, label: meta.label }))
const hasActiveFilter = computed(() => Boolean(filters.keyword.trim() || filters.status || filters.range))
const columns = [
  { title: '申请信息', key: 'request', dataIndex: 'title', width: 320 },
  { title: '申请金额', key: 'amount', dataIndex: 'totalAmount', width: 145, align: 'right' as const },
  { title: '当前状态', key: 'status', dataIndex: 'status', width: 112 },
  { title: '当前流程节点', key: 'node', dataIndex: 'currentNodeName', width: 196 },
  { title: '最近更新', key: 'updatedAt', dataIndex: 'updatedAt', width: 174 },
  { title: '操作', key: 'actions', width: 146, fixed: 'right' as const },
]

function tagColor(status: RequestStatus): string | undefined {
  const color = REQUEST_STATUS_META[status]?.color
  return !color || color === 'default' ? undefined : color
}

async function load() {
  loading.value = true
  try {
    const params: Record<string, string | number> = { page: page.value, size: size.value }
    if (filters.keyword.trim()) params.keyword = filters.keyword.trim()
    if (filters.status) params.status = filters.status
    if (filters.range?.length === 2) {
      params.dateFrom = filters.range[0].format('YYYY-MM-DD')
      params.dateTo = filters.range[1].format('YYYY-MM-DD')
    }
    const result = await requestApi.listMine(params)
    rows.value = result.items
    total.value = result.total
  } catch (e) {
    message.error(errorMessage(e))
  } finally {
    loading.value = false
  }
}

async function loadCounts() {
  try {
    const summary = await dashboardApi.summary()
    Object.assign(counts, summary.myStatusCounts)
    totalAll.value = summary.myTotalCount
    badges.todoCount = summary.todoCount
    badges.processedCount = summary.processedCount
    badges.paymentActionCount = summary.paymentActionCount
  } catch {
    // The table error already explains connectivity issues.
  }
}

function search() {
  page.value = 1
  load()
}

function reset() {
  filters.keyword = ''
  filters.status = undefined
  filters.range = null
  page.value = 1
  load()
}

function quickFilter(status: string) {
  filters.status = status || undefined
  page.value = 1
  load()
}

function onPageChange(nextPage: number, nextSize: number) {
  page.value = nextPage
  size.value = nextSize
  load()
}

function goDetail(id: number) {
  router.push({ name: 'request-detail', params: { id } })
}

onMounted(() => {
  load()
  loadCounts()
})
</script>

<style scoped>
.overview-strip {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  padding: 8px;
}

.overview-item {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 13px 15px;
  border-radius: 12px;
  cursor: pointer;
  transition: background 0.16s ease;
  position: relative;
}

.overview-item:hover {
  background: #f6f8fd;
}

.overview-item.active {
  background: #eef2ff;
}

.overview-item.active::after {
  content: '';
  position: absolute;
  left: 15px;
  right: 15px;
  bottom: 4px;
  height: 2px;
  border-radius: 2px;
  background: #3156e8;
}

.overview-dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  flex: 0 0 9px;
  box-shadow: 0 0 0 4px rgba(148, 163, 184, 0.13);
}

.overview-dot.all { background: #3156e8; box-shadow: 0 0 0 4px rgba(49, 86, 232, 0.12); }
.overview-dot.draft { background: #94a3b8; box-shadow: 0 0 0 4px rgba(148, 163, 184, 0.13); }
.overview-dot.pending { background: #4080f0; box-shadow: 0 0 0 4px rgba(64, 128, 240, 0.12); }
.overview-dot.returned { background: #e8941a; box-shadow: 0 0 0 4px rgba(232, 148, 26, 0.12); }
.overview-dot.approved { background: #0fa6a5; box-shadow: 0 0 0 4px rgba(15, 166, 165, 0.12); }
.overview-dot.paid { background: #159a6b; box-shadow: 0 0 0 4px rgba(21, 154, 107, 0.12); }

.overview-label {
  font-size: 11.5px;
  color: #7d89a0;
  white-space: nowrap;
}

.overview-value {
  font-size: 19px;
  line-height: 1.25;
  font-weight: 700;
  color: #1a2a48;
  margin-top: 2px;
  font-variant-numeric: tabular-nums;
}

.search-icon {
  color: #94a0b5;
}

.filter-spacer {
  flex: 1;
}

.filter-summary {
  font-size: 12.5px;
  color: #8894aa;
  white-space: nowrap;
}

.filter-summary strong {
  color: #3156e8;
  font-weight: 650;
}

.request-cell {
  line-height: 1.45;
}

.request-title {
  font-weight: 600;
  color: #223451;
  font-size: 13.5px;
  line-height: 1.5;
}

.request-title:hover {
  color: #3156e8;
}

.request-sub {
  margin-top: 4px;
  color: #8c97ac;
  font-size: 11.5px;
  display: flex;
  align-items: center;
  gap: 5px;
}

.dot-sep {
  color: #c3cbd9;
}

.amount {
  font-size: 14px;
  color: #1d2e4d;
}

.status-tag {
  border-radius: 6px;
  padding: 1px 8px;
  font-weight: 580;
  margin-inline-end: 0;
}

.node-cell {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  color: #334563;
  font-weight: 540;
}

.node-pulse {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #4080f0;
  box-shadow: 0 0 0 3px rgba(64, 128, 240, 0.14);
}

.node-cell.warning { color: #c27a0a; font-weight: 560; }
.node-cell.danger { color: #d34646; font-weight: 560; }
.node-cell.cyan { color: #0c8f90; font-weight: 560; }

.node-round {
  font-size: 11px;
  color: #929db1;
  margin-top: 4px;
  padding-left: 12px;
}

.time-main {
  font-size: 12.5px;
  color: #3f4f6b;
}

.time-sub {
  font-size: 11px;
  color: #97a2b5;
  margin-top: 3px;
}

@media (max-width: 1100px) {
  .overview-strip {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .overview-strip {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .pf-filter-bar :deep(.ant-input-affix-wrapper),
  .pf-filter-bar :deep(.ant-select),
  .pf-filter-bar :deep(.ant-picker) {
    width: 100% !important;
  }
  .filter-spacer {
    display: none;
  }
}
</style>
