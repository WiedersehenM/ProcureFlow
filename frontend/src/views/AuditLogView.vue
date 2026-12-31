<template>
  <div class="pf-page">
    <div class="pf-page-heading">
      <div>
        <h1 class="pf-page-title">审计日志</h1>
        <p class="pf-page-subtitle">关键业务动作以追加方式记录，包含操作人、时间、关联单据、详情与链路追踪号，支持按动作和日期检索。</p>
      </div>
      <a-button :loading="loading" @click="load"><ReloadOutlined /> 刷新日志</a-button>
    </div>

    <div class="audit-banner pf-card">
      <div class="audit-banner-icon"><HistoryOutlined /></div>
      <div class="audit-banner-copy">
        <div class="audit-banner-title">可追溯、不可篡改的审计轨迹</div>
        <div class="audit-banner-text">系统仅提供追加写入能力，不暴露修改或删除审计记录的接口；付款回调、主动对账与规则变更同样纳入审计范围。</div>
      </div>
      <div class="audit-stats">
        <div class="audit-stat-value">{{ total }}</div>
        <div class="audit-stat-label">当前筛选结果</div>
      </div>
    </div>

    <div class="pf-card pf-filter-bar">
      <a-select
        v-model:value="filters.action"
        placeholder="全部动作"
        allow-clear
        show-search
        option-filter-prop="label"
        :options="AUDIT_ACTION_OPTIONS"
        style="width: 190px"
      />
      <a-input v-model:value="filters.keyword" placeholder="搜索详情、操作人、动作或申请 ID" allow-clear style="width: 290px" @press-enter="search">
        <template #prefix><SearchOutlined class="search-icon" /></template>
      </a-input>
      <a-range-picker v-model:value="filters.range" :placeholder="['开始日期', '结束日期']" style="width: 270px" />
      <a-button type="primary" @click="search"><SearchOutlined /> 查询</a-button>
      <a-button @click="reset">重置</a-button>
    </div>

    <div class="pf-card pf-table-card audit-table-card">
      <a-table :columns="columns" :data-source="rows" :loading="loading" :pagination="false" row-key="id" :scroll="{ x: 1250 }" size="middle">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'createdAt'">
            <div class="audit-time">{{ formatDate(record.createdAt) }}</div>
            <div class="audit-clock pf-mono">{{ formatClock(record.createdAt) }}</div>
          </template>
          <template v-else-if="column.key === 'action'">
            <a-tag :color="auditColor(record.action)" class="action-tag">{{ actionLabel(record.action) }}</a-tag>
            <div class="action-code pf-mono">{{ record.action }}</div>
          </template>
          <template v-else-if="column.key === 'actor'">
            <div class="actor-cell">
              <span class="actor-avatar" :class="{ system: record.actorId === null }">{{ String(record.actorName || '?').slice(0, 1) }}</span>
              <div>
                <div class="actor-name">{{ record.actorName }}</div>
                <div class="actor-role">{{ formatRoleList(record.actorRole) || '系统' }}</div>
              </div>
            </div>
          </template>
          <template v-else-if="column.key === 'entity'">
            <template v-if="record.requestId">
              <a v-if="canOpenRequest" class="entity-link" @click="router.push({ name: 'request-detail', params: { id: record.requestId } })">申请 #{{ record.requestId }}</a>
              <span v-else class="entity-link static">申请 #{{ record.requestId }}</span>
            </template>
            <template v-else-if="record.entityType === 'APPROVAL_RULE'">
              <span class="entity-rule"><ApartmentOutlined /> 规则 #{{ record.entityId }}</span>
            </template>
            <span v-else class="pf-muted">—</span>
          </template>
          <template v-else-if="column.key === 'detail'">
            <div class="detail-text">{{ record.detail || '—' }}</div>
          </template>
          <template v-else-if="column.key === 'traceId'">
            <a-tooltip :title="record.traceId ? `链路追踪号：${record.traceId}` : '系统任务无请求链路'">
              <span class="trace-id pf-mono">{{ record.traceId ? record.traceId.slice(0, 10) + '…' : 'system' }}</span>
            </a-tooltip>
          </template>
        </template>
        <template #emptyText>
          <div class="pf-empty">
            <div class="pf-empty-icon"><HistoryOutlined /></div>
            <div class="pf-empty-title">没有符合条件的审计记录</div>
            <div class="pf-empty-desc">请调整动作、关键词或日期范围后重试。</div>
            <a-button @click="reset">清空筛选</a-button>
          </div>
        </template>
      </a-table>
      <a-pagination
        v-if="total > 0"
        :current="page"
        :page-size="size"
        :total="total"
        :show-size-changer="true"
        :page-size-options="['10', '15', '30', '50']"
        :show-total="(t: number) => `共 ${t} 条审计记录`"
        @change="onPageChange"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import dayjs, { type Dayjs } from 'dayjs'
import { message } from 'ant-design-vue'
import { ApartmentOutlined, HistoryOutlined, ReloadOutlined, SearchOutlined } from '@ant-design/icons-vue'
import { auditApi } from '@/api'
import { errorMessage } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import type { AuditLog } from '@/types'
import { AUDIT_ACTION_META, AUDIT_ACTION_OPTIONS, actionLabel, auditActionColor, formatRoleList } from '@/utils/constants'
import { formatDateTime } from '@/utils/format'

const auth = useAuthStore()
const router = useRouter()
const canOpenRequest = computed(() => auth.hasRole('ADMIN'))

const rows = ref<AuditLog[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(15)
const loading = ref(false)
const filters = reactive({
  action: undefined as string | undefined,
  keyword: '',
  range: null as [Dayjs, Dayjs] | null,
})

const columns = [
  { title: '发生时间', key: 'createdAt', width: 150 },
  { title: '动作', key: 'action', width: 180 },
  { title: '操作人', key: 'actor', width: 175 },
  { title: '关联对象', key: 'entity', width: 118 },
  { title: '详情', key: 'detail', width: 430 },
  { title: '链路追踪', key: 'traceId', width: 125 },
]

function auditColor(action: string): string | undefined {
  const color = auditActionColor(action)
  return color === 'default' ? undefined : color
}

function formatDate(value: string): string {
  return formatDateTime(value).slice(0, 10)
}

function formatClock(value: string): string {
  return formatDateTime(value).slice(11)
}

async function load() {
  loading.value = true
  try {
    const params: { page: number; size: number; action?: string; keyword?: string; dateFrom?: string; dateTo?: string } = {
      page: page.value,
      size: size.value,
    }
    if (filters.action) params.action = filters.action
    if (filters.keyword.trim()) params.keyword = filters.keyword.trim()
    if (filters.range?.length === 2) {
      params.dateFrom = filters.range[0].format('YYYY-MM-DD')
      params.dateTo = filters.range[1].format('YYYY-MM-DD')
    }
    const result = await auditApi.search(params)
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
  filters.action = undefined
  filters.keyword = ''
  filters.range = null
  page.value = 1
  load()
}

function onPageChange(nextPage: number, nextSize: number) {
  page.value = nextPage
  size.value = nextSize
  load()
}

onMounted(load)
</script>

<style scoped>
.audit-banner {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 18px 22px;
  background:
    radial-gradient(circle at 95% 20%, rgba(72, 112, 245, 0.09), transparent 30%),
    linear-gradient(135deg, #fff, #f8faff);
}

.audit-banner-icon {
  width: 42px;
  height: 42px;
  flex: 0 0 42px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 19px;
  color: #3156e8;
  background: #eaf0ff;
}

.audit-banner-copy { flex: 1; min-width: 0; }
.audit-banner-title { font-size: 13.5px; font-weight: 660; color: #1f3355; }
.audit-banner-text { margin-top: 4px; font-size: 12px; color: #7e8ca4; line-height: 1.65; }
.audit-stats { flex: 0 0 auto; text-align: right; padding-left: 22px; border-left: 1px solid #e8edf6; }
.audit-stat-value { font-size: 24px; font-weight: 740; line-height: 1.2; color: #2644b4; font-variant-numeric: tabular-nums; }
.audit-stat-label { margin-top: 3px; font-size: 11px; color: #909cb1; }

.search-icon { color: #94a0b5; }
.audit-table-card { overflow: hidden; }
.audit-time { font-size: 12.5px; color: #334766; font-weight: 530; font-variant-numeric: tabular-nums; }
.audit-clock { margin-top: 2px; font-size: 11px; color: #8c99b0; }
.action-tag { border-radius: 6px; font-weight: 590; margin-inline-end: 0; }
.action-code { margin-top: 4px; font-size: 9.5px; color: #9aa6b9; letter-spacing: 0.2px; }
.actor-cell { display: flex; align-items: center; gap: 8px; }
.actor-avatar {
  width: 29px;
  height: 29px;
  flex: 0 0 29px;
  border-radius: 9px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 11.5px;
  font-weight: 650;
  color: #3156e8;
  background: #eaf0ff;
}
.actor-avatar.system { color: #6d4de8; background: #f1edff; }
.actor-name { font-size: 12.5px; font-weight: 580; color: #2d3f5e; line-height: 1.4; }
.actor-role { margin-top: 2px; font-size: 10.5px; color: #8f9bb0; }
.entity-link { font-size: 12px; font-weight: 560; cursor: pointer; }
.entity-link.static { color: #657693; cursor: default; }
.entity-rule { display: inline-flex; align-items: center; gap: 4px; font-size: 12px; color: #5c6e8d; white-space: nowrap; }
.detail-text { font-size: 12.5px; line-height: 1.72; color: #55647e; word-break: break-word; }
.trace-id {
  display: inline-block;
  font-size: 10.5px;
  color: #7f8fa9;
  background: #f3f6fb;
  padding: 2px 6px;
  border-radius: 5px;
  cursor: help;
}

@media (max-width: 760px) {
  .audit-banner { align-items: flex-start; }
  .audit-stats { display: none; }
  .pf-filter-bar :deep(.ant-input-affix-wrapper),
  .pf-filter-bar :deep(.ant-select),
  .pf-filter-bar :deep(.ant-picker) { width: 100% !important; }
}
</style>
