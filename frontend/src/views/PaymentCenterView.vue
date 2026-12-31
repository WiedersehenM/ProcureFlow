<template>
  <div class="pf-page">
    <div class="pf-page-heading">
      <div>
        <h1 class="pf-page-title">付款管理</h1>
        <p class="pf-page-subtitle">审批通过后由出纳发起对公付款，付款结果以签名回调异步确认，异常记录由主动对账补偿。</p>
      </div>
      <a-button :loading="loading" @click="load"><SyncOutlined /> 刷新列表</a-button>
    </div>

    <a-alert type="info" show-icon class="demo-alert">
      <template #message>模拟支付网关演示场景</template>
      <template #description>
        <div class="demo-scenarios">
          <span><b>尾号 8888</b> 首次失败，重试后成功</span>
          <span><b>尾号 9999</b> 持续失败，达到最大尝试次数</span>
          <span><b>尾号 7777</b> 模拟回调丢失，由同步或定时对账补偿</span>
          <span><b>其他尾号</b> 正常成功（含默认 0000）</span>
        </div>
      </template>
    </a-alert>

    <div class="pf-card pf-filter-bar payment-filter">
      <a-radio-group v-model:value="filterStatus" button-style="solid" class="stage-group" @change="onStatusChange">
        <a-radio-button value="">全部</a-radio-button>
        <a-radio-button value="APPROVED">待发起付款</a-radio-button>
        <a-radio-button value="PAYING">付款中</a-radio-button>
        <a-radio-button value="PAYMENT_FAILED">付款失败</a-radio-button>
        <a-radio-button value="PAID">已付款</a-radio-button>
      </a-radio-group>
      <div class="filter-spacer"></div>
      <a-input v-model:value="keyword" placeholder="搜索申请编号、标题、收款方或付款单号" allow-clear style="width: 300px" @press-enter="search">
        <template #prefix><SearchOutlined class="search-icon" /></template>
      </a-input>
      <a-button type="primary" @click="search"><SearchOutlined /> 查询</a-button>
      <span class="filter-total">共 <strong>{{ total }}</strong> 笔</span>
    </div>

    <div class="pf-card pf-table-card">
      <a-table :columns="columns" :data-source="rows" :loading="loading" :pagination="false" row-key="requestId" :scroll="{ x: 1080 }">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'request'">
            <div class="request-title pf-link" @click="viewRequest(record.requestId)">{{ record.title }}</div>
            <div class="request-sub"><span class="pf-mono">{{ record.requestNo }}</span><span class="dot-sep">·</span>{{ record.applicantName }} · {{ record.departmentName }}</div>
          </template>
          <template v-else-if="column.key === 'payee'">
            <div class="payee-name">{{ record.payeeName }}</div>
            <div class="payee-bank">{{ record.payeeBank }}</div>
            <div class="payee-account pf-mono">{{ maskAccount(record.payeeAccount) }}</div>
          </template>
          <template v-else-if="column.key === 'amount'">
            <span class="pf-money amount">{{ formatMoney(record.amount) }}</span>
          </template>
          <template v-else-if="column.key === 'requestStatus'">
            <a-tag :color="requestTagColor(record.requestStatus)" class="status-tag">{{ REQUEST_STATUS_META[record.requestStatus]?.label || record.requestStatus }}</a-tag>
          </template>
          <template v-else-if="column.key === 'payment'">
            <template v-if="record.paymentStatus">
              <span class="pay-status" :class="`pay-${record.paymentStatus.toLowerCase()}`"><i></i>{{ PAYMENT_STATUS_META[record.paymentStatus]?.label || record.paymentStatus }}</span>
              <div v-if="record.failureReason" class="failure-reason" :title="record.failureReason"><CloseCircleOutlined /> {{ record.failureReason }}</div>
              <div v-else-if="record.lastError" class="failure-reason warning" :title="record.lastError"><ExclamationCircleOutlined /> {{ record.lastError }}</div>
              <a-button v-if="record.paymentNo" type="link" size="small" class="callback-link" @click="openCallbacks(record)"><FileSearchOutlined /> 回调日志</a-button>
            </template>
            <span v-else class="pay-status pay-pending"><i></i>待发起付款</span>
          </template>
          <template v-else-if="column.key === 'attempts'">
            <template v-if="record.attemptNo">
              <div class="attempt-text"><strong>{{ record.attemptNo }}</strong> / {{ record.maxAttempts }} 次</div>
              <div class="attempt-dots">
                <span v-for="n in record.maxAttempts" :key="n" :class="{ used: n <= record.attemptNo, failed: n <= record.attemptNo && record.requestStatus === 'PAYMENT_FAILED' && n === record.attemptNo }"></span>
              </div>
            </template>
            <span v-else class="pf-muted">—</span>
          </template>
          <template v-else-if="column.key === 'actions'">
            <a-space :size="4">
              <a-button v-if="record.requestStatus === 'APPROVED' && auth.hasPermission('PAYMENT_EXECUTE')" type="primary" size="small" :loading="actionKey === `pay-${record.requestId}`" @click="initiate(record)">
                <WalletOutlined /> 发起付款
              </a-button>
              <a-tooltip v-else-if="record.requestStatus === 'PAYMENT_FAILED' && auth.hasPermission('PAYMENT_EXECUTE')" :title="(record.attemptNo || 0) >= (record.maxAttempts || 0) ? '已达最大重试次数，请联系管理员核查' : '使用相同付款单号重试付款'">
                <a-button type="primary" size="small" :loading="actionKey === `retry-${record.paymentNo}`" :disabled="(record.attemptNo || 0) >= (record.maxAttempts || 0)" @click="retry(record)">
                  <ReloadOutlined /> 重试付款
                </a-button>
              </a-tooltip>
              <a-button v-else-if="record.requestStatus === 'PAYING' && auth.hasPermission('PAYMENT_EXECUTE')" size="small" :loading="actionKey === `sync-${record.paymentNo}`" @click="sync(record)">
                <SyncOutlined /> 同步状态
              </a-button>
              <a-button type="link" size="small" @click="viewRequest(record.requestId)"><EyeOutlined /> 查看</a-button>
            </a-space>
          </template>
        </template>
        <template #emptyText>
          <div class="pf-empty">
            <div class="pf-empty-icon"><BankOutlined /></div>
            <div class="pf-empty-title">{{ keyword || filterStatus ? '没有符合条件的付款记录' : '暂无待处理的付款' }}</div>
            <div class="pf-empty-desc">{{ keyword || filterStatus ? '试试调整状态筛选或搜索条件。' : '采购申请通过全部审批后会出现在这里，等待出纳发起付款。' }}</div>
            <a-button v-if="keyword || filterStatus" @click="reset">清空筛选</a-button>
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
        :show-total="(t: number) => `共 ${t} 笔付款`"
        @change="onPageChange"
      />
    </div>

    <a-drawer v-model:open="callbacksOpen" title="回调与回执日志" :width="640" placement="right">
      <template v-if="callbackPayment">
        <div class="drawer-summary">
          <div>
            <div class="drawer-title">{{ callbackPayment.title }}</div>
            <div class="drawer-sub pf-mono">{{ callbackPayment.paymentNo }} · {{ callbackPayment.requestNo }}</div>
          </div>
          <span class="drawer-amount pf-money">{{ formatMoney(callbackPayment.amount) }}</span>
        </div>
        <div class="drawer-note"><SafetyCertificateOutlined /> 回调使用 HMAC-SHA256 验签；事件 ID 唯一约束保证相同结果不会重复入账。</div>
        <a-spin :spinning="callbacksLoading">
          <div v-if="callbackLogs.length > 0" class="callback-list">
            <div v-for="log in callbackLogs" :key="log.id" class="callback-item">
              <div class="callback-head">
                <span class="callback-status" :class="`cb-${log.processStatus.toLowerCase()}`"><component :is="callbackIcon(log.processStatus)" /> {{ callbackStatusLabel(log.processStatus) }}</span>
                <span class="callback-origin">{{ log.origin === 'RECONCILE' ? '主动对账' : log.origin === 'CALLBACK' ? '异步回调' : log.origin }}</span>
                <span class="callback-time">{{ formatDateTime(log.receivedAt) }}</span>
              </div>
              <div v-if="log.resultMessage" class="callback-message">{{ log.resultMessage }}</div>
              <div class="callback-meta">
                <span>事件 <code>{{ log.eventId || '—' }}</code></span>
                <span>验签 <b :class="log.signatureValid === 1 ? 'ok' : 'bad'">{{ log.signatureValid === 1 ? '通过' : '失败' }}</b></span>
                <span v-if="log.processedAt">处理于 {{ formatDateTime(log.processedAt) }}</span>
              </div>
              <details v-if="log.rawPayload" class="raw-details">
                <summary>查看原始回调报文</summary>
                <pre>{{ prettyPayload(log.rawPayload) }}</pre>
              </details>
            </div>
          </div>
          <div v-else-if="!callbacksLoading" class="pf-empty callback-empty">
            <div class="pf-empty-icon"><FileSearchOutlined /></div>
            <div class="pf-empty-title">暂无回调记录</div>
            <div class="pf-empty-desc">付款指令可能仍在处理中，或回调尚未到达。可尝试点击「同步状态」主动向网关查询。</div>
          </div>
        </a-spin>
      </template>
    </a-drawer>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Modal, message } from 'ant-design-vue'
import {
  BankOutlined, CheckCircleOutlined, CloseCircleFilled, CloseCircleOutlined, ClockCircleOutlined, ExclamationCircleOutlined,
  EyeOutlined, FileSearchOutlined, LoadingOutlined, MinusCircleOutlined, ReloadOutlined, SafetyCertificateOutlined,
  SearchOutlined, SyncOutlined, WalletOutlined,
} from '@ant-design/icons-vue'
import { paymentApi } from '@/api'
import { errorMessage } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { useBadgeStore } from '@/stores/badges'
import type { PaymentCallbackLog, PaymentQueueItem } from '@/types'
import { PAYMENT_STATUS_META, REQUEST_STATUS_META } from '@/utils/constants'
import { formatDateTime, formatMoney, maskAccount } from '@/utils/format'

const auth = useAuthStore()
const badges = useBadgeStore()
const router = useRouter()

const rows = ref<PaymentQueueItem[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const keyword = ref('')
const filterStatus = ref('')
const loading = ref(false)
const actionKey = ref('')

const callbacksOpen = ref(false)
const callbacksLoading = ref(false)
const callbackPayment = ref<PaymentQueueItem | null>(null)
const callbackLogs = ref<PaymentCallbackLog[]>([])

const columns = [
  { title: '采购申请', key: 'request', width: 244 },
  { title: '收款方信息', key: 'payee', width: 186 },
  { title: '付款金额', key: 'amount', width: 112, align: 'right' as const },
  { title: '申请状态', key: 'requestStatus', width: 102 },
  { title: '付款状态 / 回执', key: 'payment', width: 170 },
  { title: '付款尝试', key: 'attempts', width: 84 },
  { title: '操作', key: 'actions', width: 182, fixed: 'right' as const },
]

function requestTagColor(status: string): string | undefined {
  const color = REQUEST_STATUS_META[status]?.color
  return !color || color === 'default' ? undefined : color
}

function callbackStatusLabel(status: string): string {
  return ({
    PROCESSED: '已入账处理',
    DUPLICATE: '重复事件已幂等忽略',
    IGNORED: '已忽略',
    REJECTED_SIGNATURE: '验签失败已拒绝',
    RECEIVED: '已接收处理中',
    FAILED: '处理失败待重试',
  } as Record<string, string>)[status] || status
}

function callbackIcon(status: string) {
  if (status === 'PROCESSED') return CheckCircleOutlined
  if (status === 'DUPLICATE') return MinusCircleOutlined
  if (status === 'REJECTED_SIGNATURE' || status === 'FAILED') return CloseCircleFilled
  if (status === 'IGNORED') return ExclamationCircleOutlined
  return LoadingOutlined
}

function prettyPayload(raw: string): string {
  try {
    return JSON.stringify(JSON.parse(raw), null, 2)
  } catch {
    return raw
  }
}

async function load() {
  loading.value = true
  try {
    const params: { page: number; size: number; status?: string; keyword?: string } = { page: page.value, size: size.value }
    if (filterStatus.value) params.status = filterStatus.value
    if (keyword.value.trim()) params.keyword = keyword.value.trim()
    const result = await paymentApi.queue(params)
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
  filterStatus.value = ''
  page.value = 1
  load()
}

function onStatusChange() {
  page.value = 1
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

function confirmPayment(title: string, content: string, okText: string, onOk: () => Promise<void>) {
  Modal.confirm({
    title,
    content,
    okText,
    cancelText: '取消',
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

function initiate(record: PaymentQueueItem) {
  confirmPayment(
    '发起对公付款',
    `确认向「${record.payeeName}」发起 ${formatMoney(record.amount)} 的对公付款？指令将发送至模拟支付网关，付款结果以签名回调为准。`,
    '确认发起付款',
    async () => {
      actionKey.value = `pay-${record.requestId}`
      try {
        const payment = await paymentApi.initiate(record.requestId)
        if (payment.lastError) message.warning('付款单已创建，但指令下发异常，系统将自动对账补偿')
        else message.success('付款指令已提交，等待模拟支付网关异步回调')
        await load()
        badges.refresh()
      } finally {
        actionKey.value = ''
      }
    },
  )
}

function retry(record: PaymentQueueItem) {
  if (!record.paymentNo) return
  confirmPayment(
    '重试付款',
    `将使用相同付款单号 ${record.paymentNo} 发起第 ${(record.attemptNo || 0) + 1} 次尝试（最多 ${record.maxAttempts} 次）。上次失败原因：${record.failureReason || '未知'}。确认重试？`,
    '确认重试',
    async () => {
      actionKey.value = `retry-${record.paymentNo}`
      try {
        const payment = await paymentApi.retry(record.paymentNo as string)
        if (payment.lastError) message.warning('重试记录已创建，但指令下发异常，系统将自动对账补偿')
        else message.success('重试付款指令已提交，等待异步回调')
        await load()
        badges.refresh()
      } finally {
        actionKey.value = ''
      }
    },
  )
}

function sync(record: PaymentQueueItem) {
  if (!record.paymentNo) return
  confirmPayment(
    '同步支付网关状态',
    '将主动向模拟支付网关查询该付款单的最新状态，并把成功或失败结果幂等入账。确认立即同步？',
    '立即同步',
    async () => {
      actionKey.value = `sync-${record.paymentNo}`
      try {
        const payment = await paymentApi.sync(record.paymentNo as string)
        if (payment.status === 'SUCCESS') message.success('对账完成：网关确认付款成功，申请已更新为已付款')
        else if (payment.status === 'FAILED') message.warning('对账完成：网关返回付款失败，可查看失败原因并重试')
        else if (payment.lastError) message.warning(payment.lastError)
        else message.info('已向网关查询，付款仍在处理中，请稍后再同步')
        await load()
        badges.refresh()
      } finally {
        actionKey.value = ''
      }
    },
  )
}

async function openCallbacks(record: PaymentQueueItem) {
  if (!record.paymentNo) return
  callbackPayment.value = record
  callbackLogs.value = []
  callbacksOpen.value = true
  callbacksLoading.value = true
  try {
    callbackLogs.value = await paymentApi.callbacks(record.paymentNo)
  } catch (e) {
    message.error(errorMessage(e))
  } finally {
    callbacksLoading.value = false
  }
}

onMounted(() => {
  load()
  badges.refresh()
})
</script>

<style scoped>
.demo-alert {
  border-radius: 14px;
  border-color: #dbe7ff;
  background: linear-gradient(135deg, #f5f8ff, #f2fbfb);
}

.demo-scenarios {
  display: flex;
  flex-wrap: wrap;
  gap: 7px 10px;
  margin-top: 3px;
}

.demo-scenarios span {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 9px;
  border-radius: 7px;
  background: rgba(255, 255, 255, 0.78);
  border: 1px solid rgba(177, 196, 239, 0.45);
  font-size: 11.5px;
  color: #546888;
  line-height: 1.55;
}

.demo-scenarios b { color: #29469f; font-weight: 640; }

.payment-filter { row-gap: 10px; }
.stage-group :deep(.ant-radio-button-wrapper) { height: 36px; line-height: 34px; font-size: 12.5px; }
.stage-group :deep(.ant-radio-button-wrapper:first-child) { border-start-start-radius: 9px; border-end-start-radius: 9px; }
.stage-group :deep(.ant-radio-button-wrapper:last-child) { border-start-end-radius: 9px; border-end-end-radius: 9px; }
.stage-group :deep(.ant-radio-button-wrapper-checked) { box-shadow: 0 4px 12px rgba(49, 86, 232, 0.22); }

.filter-spacer { flex: 1; }
.search-icon { color: #94a0b5; }
.filter-total { font-size: 12.5px; color: #8995aa; white-space: nowrap; }
.filter-total strong { color: #3156e8; font-weight: 660; }

.request-title { font-size: 13.5px; font-weight: 600; color: #223451; line-height: 1.5; }
.request-title:hover { color: #3156e8; }
.request-sub { display: flex; align-items: center; flex-wrap: wrap; gap: 5px; margin-top: 4px; font-size: 11.5px; color: #8c97ac; }
.dot-sep { color: #c4ccda; }

.payee-name { font-size: 13px; font-weight: 580; color: #293b5b; line-height: 1.45; }
.payee-bank { margin-top: 3px; font-size: 11.5px; color: #7f8ca4; line-height: 1.5; }
.payee-account { margin-top: 3px; font-size: 11px; color: #97a3b7; letter-spacing: 0.2px; }

.amount { font-size: 14px; color: #1d2f50; }
.status-tag { border-radius: 6px; font-weight: 580; margin-inline-end: 0; }
.approved-at { margin-top: 5px; font-size: 10.5px; color: #929db1; white-space: nowrap; }

.pay-status {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 3px 9px;
  border-radius: 7px;
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
}

.pay-status i { width: 6px; height: 6px; border-radius: 50%; background: currentColor; }
.pay-status.pay-processing { color: #3156e8; background: #edf2ff; }
.pay-status.pay-success { color: #11845a; background: #e7f8f1; }
.pay-status.pay-failed { color: #cf4444; background: #fdeeee; }
.pay-status.pay-pending { color: #0c8c8d; background: #e6f8f8; }

.failure-reason {
  display: flex;
  align-items: flex-start;
  gap: 4px;
  margin-top: 6px;
  font-size: 11px;
  color: #be4646;
  line-height: 1.55;
  max-width: 170px;
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.failure-reason.warning { color: #b77a13; }
.failure-reason :deep(.anticon) { margin-top: 2px; flex: 0 0 auto; }
.callback-link { padding: 0 !important; height: auto !important; font-size: 11.5px; margin-top: 5px; }

.attempt-text { font-size: 12.5px; color: #64738d; white-space: nowrap; }
.attempt-text strong { color: #253a5e; font-weight: 680; }
.attempt-dots { display: flex; gap: 4px; margin-top: 6px; }
.attempt-dots span {
  width: 12px;
  height: 4px;
  border-radius: 3px;
  background: #e6ebf4;
}
.attempt-dots span.used { background: #6a85f0; }
.attempt-dots span.failed { background: #e06565; }

.drawer-summary {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
  padding: 15px 16px;
  border-radius: 13px;
  background: linear-gradient(135deg, #f4f7ff, #f0f9fa);
  border: 1px solid #e2eafb;
}
.drawer-title { font-size: 14.5px; font-weight: 650; color: #223553; line-height: 1.5; }
.drawer-sub { margin-top: 5px; font-size: 11.5px; color: #8190aa; }
.drawer-amount { font-size: 20px; color: #2344b9; white-space: nowrap; font-weight: 740; letter-spacing: -0.3px; }
.drawer-note {
  display: flex;
  align-items: flex-start;
  gap: 7px;
  margin: 14px 0 16px;
  padding: 10px 12px;
  border-radius: 10px;
  background: #fffaf0;
  border: 1px solid #f9ecd4;
  color: #8b6a32;
  font-size: 11.5px;
  line-height: 1.65;
}
.drawer-note :deep(.anticon) { margin-top: 3px; color: #d99116; }
.callback-list { display: flex; flex-direction: column; gap: 12px; }
.callback-item {
  padding: 14px 15px;
  border-radius: 13px;
  border: 1px solid #e9edf5;
  background: #fff;
  box-shadow: 0 4px 14px rgba(22, 42, 92, 0.04);
}
.callback-head { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; }
.callback-status {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12px;
  font-weight: 620;
  padding: 2px 8px;
  border-radius: 6px;
}
.callback-status.cb-processed { color: #11845a; background: #e7f8f1; }
.callback-status.cb-duplicate { color: #3156e8; background: #edf2ff; }
.callback-status.cb-ignored { color: #b7790f; background: #fff4e3; }
.callback-status.cb-rejected_signature,
.callback-status.cb-failed { color: #cf4444; background: #fdeeee; }
.callback-status.cb-received { color: #3156e8; background: #edf2ff; }
.callback-origin { font-size: 11px; color: #7586a3; background: #f3f6fb; padding: 2px 7px; border-radius: 5px; }
.callback-time { margin-left: auto; font-size: 11px; color: #95a0b4; font-variant-numeric: tabular-nums; }
.callback-message { margin-top: 9px; font-size: 12.5px; color: #53627d; line-height: 1.65; }
.callback-meta { display: flex; flex-wrap: wrap; gap: 5px 14px; margin-top: 8px; font-size: 11px; color: #8b97ac; }
.callback-meta code { font-family: 'JetBrains Mono', Consolas, monospace; background: #f2f5fa; padding: 1px 5px; border-radius: 4px; color: #536480; }
.callback-meta b.ok { color: #11845a; }
.callback-meta b.bad { color: #cf4444; }
.raw-details { margin-top: 10px; }
.raw-details summary { cursor: pointer; font-size: 11.5px; color: #5d75d6; user-select: none; }
.raw-details pre {
  margin: 8px 0 0;
  padding: 11px 12px;
  max-height: 230px;
  overflow: auto;
  border-radius: 9px;
  background: #0f1d38;
  color: #cfe0ff;
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 11px;
  line-height: 1.65;
  white-space: pre-wrap;
  word-break: break-all;
}
.callback-empty { padding-top: 28px; }

@media (max-width: 860px) {
  .payment-filter .filter-spacer { display: none; }
  .payment-filter :deep(.ant-input-affix-wrapper) { width: 100% !important; }
}
</style>
