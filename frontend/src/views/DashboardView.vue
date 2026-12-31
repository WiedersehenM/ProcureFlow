<template>
  <div class="pf-page dashboard-page">
    <section class="hero-card">
      <div class="hero-deco hero-deco-one"></div>
      <div class="hero-deco hero-deco-two"></div>
      <div class="hero-pattern"></div>
      <div class="hero-main">
        <div class="hero-date"><span class="hero-dot"></span>{{ todayText }}</div>
        <h1>{{ greeting }}，{{ auth.user?.displayName }}。</h1>
        <p>{{ roleDescription }}</p>
        <div class="hero-actions">
          <a-button v-if="auth.hasPermission('REQUEST_CREATE')" size="large" class="hero-btn-primary" @click="router.push({ name: 'request-create' })">
            <PlusOutlined /> 新建采购申请
          </a-button>
          <a-button v-if="auth.hasPermission('REQUEST_APPROVE')" size="large" class="hero-btn-ghost" @click="router.push({ name: 'approvals' })">
            <AuditOutlined /> 审批中心
            <span v-if="badges.todoCount > 0" class="hero-count">{{ badges.todoCount }}</span>
          </a-button>
          <a-button v-if="auth.hasPermission('PAYMENT_VIEW')" size="large" class="hero-btn-ghost" @click="router.push({ name: 'payments' })">
            <BankOutlined /> 付款管理
            <span v-if="auth.hasPermission('PAYMENT_EXECUTE') && badges.paymentActionCount > 0" class="hero-count">{{ badges.paymentActionCount }}</span>
          </a-button>
        </div>
      </div>
      <div class="hero-identity">
        <div class="identity-label">当前工作身份</div>
        <div class="identity-body">
          <div class="identity-avatar">{{ initial }}</div>
          <div>
            <div class="identity-role">{{ auth.primaryRoleLabel }}</div>
            <div class="identity-dept">{{ auth.user?.departmentName || '未分配部门' }} · {{ auth.user?.displayName }}</div>
          </div>
        </div>
        <div class="identity-divider"></div>
        <div class="identity-foot">
          <SafetyCertificateOutlined />
          <span>所有关键操作自动写入审计日志</span>
        </div>
      </div>
    </section>

    <a-alert v-if="error" :message="error" type="error" show-icon closable @close="error = ''" />

    <section class="stats-grid">
      <div v-for="card in statCards" :key="card.label" class="stat-card pf-card" :class="{ clickable: Boolean(card.to) }" @click="card.to && router.push(card.to)">
        <div class="stat-icon" :style="{ background: card.iconBg, color: card.iconColor }">
          <component :is="card.icon" />
        </div>
        <div class="stat-body">
          <div class="stat-label">{{ card.label }}</div>
          <div class="stat-value">
            <a-skeleton v-if="loading" active :paragraph="false" :title="{ width: 70 }" />
            <template v-else>{{ card.value }}</template>
          </div>
          <div class="stat-sub">{{ card.sub }}</div>
        </div>
        <div v-if="card.to" class="stat-arrow"><ArrowRightOutlined /></div>
      </div>
    </section>

    <section class="dashboard-grid">
      <div class="pf-card pf-card-pad recent-card">
        <div class="pf-section-head">
          <div>
            <h3 class="pf-section-title">最近的采购申请</h3>
            <div class="section-note">快速回到你最近处理的申请单</div>
          </div>
          <a-button type="link" @click="router.push({ name: 'requests' })">查看全部 <ArrowRightOutlined /></a-button>
        </div>
        <a-table
          v-if="summary && summary.recentRequests.length > 0"
          :columns="columns"
          :data-source="summary.recentRequests"
          :pagination="false"
          row-key="id"
          size="middle"
          class="recent-table"
        >
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'title'">
              <div class="recent-title">
                <span class="pf-link" @click="router.push({ name: 'request-detail', params: { id: record.id } })">{{ record.title }}</span>
                <div class="recent-no pf-mono">{{ record.requestNo }} · {{ record.departmentName }}</div>
              </div>
            </template>
            <template v-else-if="column.key === 'status'">
              <span class="status-badge" :class="`tone-${REQUEST_STATUS_META[record.status]?.tone || 'default'}`">
                <i></i>{{ REQUEST_STATUS_META[record.status]?.label || record.status }}
              </span>
            </template>
            <template v-else-if="column.key === 'amount'">
              <span class="pf-money">{{ formatMoney(record.totalAmount) }}</span>
            </template>
            <template v-else-if="column.key === 'updatedAt'">
              <span class="pf-muted time-text">{{ formatDateTime(record.updatedAt) }}</span>
            </template>
          </template>
        </a-table>
        <div v-else-if="!loading" class="pf-empty">
          <div class="pf-empty-icon"><FileTextOutlined /></div>
          <div class="pf-empty-title">还没有采购申请</div>
          <div class="pf-empty-desc">从一笔清晰的采购申请开始，让审批与付款顺畅流转。</div>
          <a-button v-if="auth.hasPermission('REQUEST_CREATE')" type="primary" @click="router.push({ name: 'request-create' })">
            <PlusOutlined /> 发起第一笔申请
          </a-button>
          <a-button v-else type="primary" @click="router.push({ name: 'approvals' })">前往审批中心</a-button>
        </div>
        <a-skeleton v-else active :paragraph="{ rows: 4 }" />
      </div>

      <div class="pf-card pf-card-pad guide-card">
        <div class="pf-section-head">
          <h3 class="pf-section-title">从申请到付款</h3>
          <span class="pf-section-hint">P2P 闭环</span>
        </div>
        <div class="guide-steps">
          <div v-for="(step, index) in guideSteps" :key="step.title" class="guide-step">
            <div class="guide-rail">
              <div class="guide-index" :style="{ background: step.bg, color: step.color }"><component :is="step.icon" /></div>
              <div v-if="index < guideSteps.length - 1" class="guide-line"></div>
            </div>
            <div class="guide-copy">
              <div class="guide-title">{{ step.title }}</div>
              <div class="guide-desc">{{ step.desc }}</div>
            </div>
          </div>
        </div>
        <div v-if="actionHint" class="guide-callout">
          <div class="callout-icon"><ThunderboltOutlined /></div>
          <div class="callout-copy">
            <div class="callout-title">{{ actionHint.title }}</div>
            <div class="callout-desc">{{ actionHint.desc }}</div>
          </div>
          <a-button size="small" type="primary" @click="router.push({ name: actionHint.to })">{{ actionHint.button }}</a-button>
        </div>
        <div v-else class="guide-quiet">
          <BulbOutlined /> 审批规则按金额自动匹配，提交时会固化流程快照。
        </div>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import dayjs from 'dayjs'
import { message } from 'ant-design-vue'
import {
  ApartmentOutlined,
  ArrowRightOutlined,
  AuditOutlined,
  BankOutlined,
  BulbOutlined,
  CheckCircleOutlined,
  ClockCircleOutlined,
  CloudServerOutlined,
  FileTextOutlined,
  PlusOutlined,
  SafetyCertificateOutlined,
  SendOutlined,
  ThunderboltOutlined,
  WalletOutlined,
} from '@ant-design/icons-vue'
import { dashboardApi } from '@/api'
import { errorMessage } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { useBadgeStore } from '@/stores/badges'
import type { DashboardSummary } from '@/types'
import { REQUEST_STATUS_META } from '@/utils/constants'
import { formatDateTime, formatMoney } from '@/utils/format'

const auth = useAuthStore()
const badges = useBadgeStore()
const router = useRouter()

const summary = ref<DashboardSummary | null>(null)
const loading = ref(true)
const error = ref('')

const todayText = computed(() => dayjs().format('YYYY年MM月DD日 · dddd'))
const initial = computed(() => (auth.user?.displayName || 'P').slice(0, 1))
const greeting = computed(() => {
  const hour = dayjs().hour()
  if (hour < 6) return '夜深了'
  if (hour < 12) return '上午好'
  if (hour < 14) return '中午好'
  if (hour < 18) return '下午好'
  return '晚上好'
})

const roleDescription = computed(() => {
  if (auth.hasPermission('PAYMENT_EXECUTE')) {
    return badges.paymentActionCount > 0
      ? `有 ${badges.paymentActionCount} 笔付款正等待处理，核对收款信息后即可发起或重试。`
      : '付款队列已处理完毕，保持对处理中记录的关注，异常会由主动对账自动补偿。'
  }
  if (auth.hasPermission('REQUEST_APPROVE')) {
    return badges.todoCount > 0
      ? `当前有 ${badges.todoCount} 项审批任务等待你的专业判断。`
      : '当前没有待处理的审批任务，可以回看已处理记录或查看我的申请。'
  }
  if (auth.hasPermission('RULE_MANAGE')) {
    return '在这里维护审批规则与金额区间，让每一笔采购流向正确的审批人。'
  }
  if (auth.hasPermission('AUDIT_VIEW')) {
    return '从申请提交到付款回执，关键动作都有迹可循，随时可以回溯与核查。'
  }
  return '提交采购需求、跟踪审批进度，并在通过后关注出纳付款与到账状态。'
})

const statCards = computed(() => {
  const counts = summary.value?.myStatusCounts
  const get = (key: string) => Number(counts?.[key as keyof typeof counts] ?? 0)
  const total = summary.value?.myTotalCount ?? 0
  const activeAmount = formatMoney(summary.value?.myActiveAmount ?? 0)
  const isApprover = auth.hasPermission('REQUEST_APPROVE')
  const canPay = auth.hasPermission('PAYMENT_VIEW')
  const third = isApprover
    ? { label: '待我审批', value: summary.value?.todoCount ?? 0, sub: `已处理 ${summary.value?.processedCount ?? 0} 条记录`, icon: AuditOutlined, iconBg: '#f1edff', iconColor: '#6d4de8', to: 'approvals' as const }
    : canPay
      ? { label: '待处理付款', value: summary.value?.paymentActionCount ?? 0, sub: '待发起与可重试的付款', icon: WalletOutlined, iconBg: '#f1edff', iconColor: '#6d4de8', to: 'payments' as const }
      : { label: '已通过申请', value: get('APPROVED') + get('PAYING') + get('PAID'), sub: `其中已付款 ${get('PAID')} 笔`, icon: SafetyCertificateOutlined, iconBg: '#f1edff', iconColor: '#6d4de8', to: undefined }
  return [
    { label: '我的申请总数', value: total, sub: `进行中金额 ${activeAmount}`, icon: FileTextOutlined, iconBg: '#eaf0ff', iconColor: '#3156e8', to: 'requests' as const },
    { label: '审批中的申请', value: get('PENDING_APPROVAL'), sub: `草稿 ${get('DRAFT')} 笔 · 已退回 ${get('RETURNED')} 笔`, icon: ClockCircleOutlined, iconBg: '#fff5e6', iconColor: '#d98a10', to: 'requests' as const },
    third,
    { label: '已完成付款', value: get('PAID'), sub: `待付款 ${get('APPROVED')} 笔 · 付款中 ${get('PAYING')} 笔`, icon: CheckCircleOutlined, iconBg: '#e7f8f1', iconColor: '#159a6b', to: undefined },
  ]
})

const columns = [
  { title: '申请标题', key: 'title', dataIndex: 'title' },
  { title: '状态', key: 'status', dataIndex: 'status', width: 118 },
  { title: '申请金额', key: 'amount', dataIndex: 'totalAmount', width: 148, align: 'right' as const },
  { title: '最近更新', key: 'updatedAt', dataIndex: 'updatedAt', width: 162 },
]

const guideSteps = [
  { title: '提交申请', desc: '填写明细、用途与收款方信息', icon: SendOutlined, bg: '#eaf0ff', color: '#3156e8' },
  { title: '智能匹配规则', desc: '按部门与金额匹配审批链并固化快照', icon: ApartmentOutlined, bg: '#f1edff', color: '#6d4de8' },
  { title: '分级审批', desc: '部门负责人、财务复核、财务负责人依次审批', icon: AuditOutlined, bg: '#fff5e6', color: '#d98a10' },
  { title: '出纳付款', desc: '审批通过后由出纳发起对公付款', icon: CloudServerOutlined, bg: '#e7f8f1', color: '#159a6b' },
  { title: '回调与对账', desc: '验签回调幂等入账，丢回调自动补偿', icon: ThunderboltOutlined, bg: '#e6f8f8', color: '#0d9292' },
]

const actionHint = computed(() => {
  if (auth.hasPermission('REQUEST_APPROVE') && badges.todoCount > 0) {
    return { title: `你有 ${badges.todoCount} 项审批待处理`, desc: '优先处理提交时间较早的申请，避免影响采购进度。', button: '去审批', to: 'approvals' as const }
  }
  if (auth.hasPermission('PAYMENT_EXECUTE') && badges.paymentActionCount > 0) {
    return { title: `有 ${badges.paymentActionCount} 笔付款待处理`, desc: '请核对收款信息后发起付款或重试失败记录。', button: '去付款', to: 'payments' as const }
  }
  return null
})

async function load() {
  loading.value = true
  error.value = ''
  try {
    summary.value = await dashboardApi.summary()
    badges.todoCount = summary.value.todoCount
    badges.processedCount = summary.value.processedCount
    badges.paymentActionCount = summary.value.paymentActionCount
  } catch (e) {
    error.value = errorMessage(e)
    message.error(error.value)
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.hero-card {
  position: relative;
  overflow: hidden;
  border-radius: 22px;
  padding: 32px 36px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 28px;
  color: #fff;
  background:
    radial-gradient(circle at 78% 8%, rgba(92, 142, 255, 0.55), transparent 34%),
    radial-gradient(circle at 12% 100%, rgba(40, 190, 185, 0.22), transparent 34%),
    linear-gradient(125deg, #0e1f44 0%, #16346f 52%, #243b96 100%);
  box-shadow: 0 18px 42px rgba(24, 49, 113, 0.22);
}

.hero-deco {
  position: absolute;
  border-radius: 50%;
  border: 1px solid rgba(255, 255, 255, 0.09);
  pointer-events: none;
}

.hero-deco-one {
  width: 380px;
  height: 380px;
  right: -130px;
  top: -160px;
  box-shadow: 0 0 0 44px rgba(255, 255, 255, 0.025), 0 0 0 90px rgba(255, 255, 255, 0.018);
}

.hero-deco-two {
  width: 170px;
  height: 170px;
  left: 42%;
  bottom: -120px;
  box-shadow: 0 0 0 34px rgba(255, 255, 255, 0.025);
}

.hero-pattern {
  position: absolute;
  inset: 0;
  opacity: 0.2;
  background-image: radial-gradient(rgba(255, 255, 255, 0.6) 1px, transparent 1px);
  background-size: 22px 22px;
  mask-image: linear-gradient(90deg, transparent 20%, rgba(0, 0, 0, 0.55) 100%);
  pointer-events: none;
}

.hero-main {
  position: relative;
  z-index: 1;
  min-width: 0;
}

.hero-date {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: rgba(208, 223, 255, 0.78);
  background: rgba(255, 255, 255, 0.08);
  border: 1px solid rgba(255, 255, 255, 0.1);
  padding: 5px 12px;
  border-radius: 20px;
  letter-spacing: 0.2px;
}

.hero-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #64e3cd;
  box-shadow: 0 0 0 4px rgba(100, 227, 205, 0.16);
}

.hero-main h1 {
  margin: 16px 0 0;
  font-size: clamp(26px, 2.6vw, 34px);
  font-weight: 720;
  letter-spacing: -0.5px;
  line-height: 1.25;
}

.hero-main p {
  margin: 10px 0 0;
  max-width: 560px;
  font-size: 14px;
  line-height: 1.75;
  color: rgba(219, 231, 255, 0.78);
}

.hero-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 22px;
}

.hero-btn-primary {
  height: 42px !important;
  border: none !important;
  color: #1b3a9c !important;
  background: #fff !important;
  font-weight: 650 !important;
  border-radius: 10px !important;
  padding: 0 18px !important;
  box-shadow: 0 8px 20px rgba(4, 14, 43, 0.2) !important;
}

.hero-btn-primary:hover {
  background: #edf3ff !important;
}

.hero-btn-ghost {
  height: 42px !important;
  color: #fff !important;
  border-color: rgba(255, 255, 255, 0.25) !important;
  background: rgba(255, 255, 255, 0.08) !important;
  border-radius: 10px !important;
  padding: 0 16px !important;
  backdrop-filter: blur(8px);
}

.hero-btn-ghost:hover {
  border-color: rgba(255, 255, 255, 0.5) !important;
  background: rgba(255, 255, 255, 0.14) !important;
}

.hero-count {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 20px;
  height: 20px;
  padding: 0 6px;
  border-radius: 10px;
  font-size: 11px;
  font-weight: 700;
  background: #ffb547;
  color: #3a2500;
  margin-left: 4px;
}

.hero-identity {
  position: relative;
  z-index: 1;
  flex: 0 0 286px;
  border-radius: 18px;
  padding: 20px;
  background: rgba(255, 255, 255, 0.085);
  border: 1px solid rgba(255, 255, 255, 0.15);
  backdrop-filter: blur(14px);
}

.identity-label {
  font-size: 11px;
  letter-spacing: 1.2px;
  color: rgba(200, 220, 255, 0.65);
  margin-bottom: 15px;
}

.identity-body {
  display: flex;
  align-items: center;
  gap: 12px;
}

.identity-avatar {
  width: 46px;
  height: 46px;
  flex: 0 0 46px;
  border-radius: 14px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  font-weight: 700;
  color: #fff;
  background: linear-gradient(135deg, rgba(255, 255, 255, 0.24), rgba(255, 255, 255, 0.08));
  border: 1px solid rgba(255, 255, 255, 0.22);
}

.identity-role {
  font-size: 16px;
  font-weight: 660;
}

.identity-dept {
  margin-top: 4px;
  font-size: 12px;
  color: rgba(210, 226, 255, 0.7);
}

.identity-divider {
  height: 1px;
  background: rgba(255, 255, 255, 0.12);
  margin: 16px 0 13px;
}

.identity-foot {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 11.5px;
  color: rgba(201, 224, 255, 0.7);
}

.identity-foot :deep(.anticon) {
  color: #75e1d4;
  font-size: 14px;
}

.stats-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

.stat-card {
  padding: 20px;
  display: flex;
  align-items: flex-start;
  gap: 14px;
  position: relative;
  transition: transform 0.18s ease, box-shadow 0.18s ease;
}

.stat-card.clickable {
  cursor: pointer;
}

.stat-card.clickable:hover {
  transform: translateY(-2px);
  box-shadow: 0 12px 28px rgba(22, 42, 92, 0.09);
}

.stat-icon {
  width: 42px;
  height: 42px;
  flex: 0 0 42px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 19px;
}

.stat-body {
  min-width: 0;
  flex: 1;
}

.stat-label {
  font-size: 12.5px;
  color: #7b869d;
  font-weight: 520;
}

.stat-value {
  margin-top: 5px;
  font-size: 27px;
  font-weight: 730;
  letter-spacing: -0.6px;
  line-height: 1.25;
  color: #13213e;
  min-height: 34px;
  display: flex;
  align-items: center;
}

.stat-value :deep(.ant-skeleton-title) {
  margin: 0 !important;
}

.stat-sub {
  margin-top: 5px;
  font-size: 11.5px;
  color: #8b96ab;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.stat-arrow {
  position: absolute;
  right: 15px;
  top: 17px;
  font-size: 11px;
  color: #b4bfd3;
}

.dashboard-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.62fr) minmax(310px, 0.8fr);
  gap: 18px;
  align-items: start;
}

.section-note {
  font-size: 12px;
  color: #8a95aa;
  margin-top: 5px;
}

.recent-card :deep(.ant-table-thead > tr > th) {
  font-size: 12px;
}

.recent-card :deep(.ant-table-tbody > tr:last-child > td) {
  border-bottom: none;
}

.recent-title {
  line-height: 1.45;
}

.recent-title .pf-link {
  font-weight: 580;
  color: #243654;
}

.recent-title .pf-link:hover {
  color: #3156e8;
}

.recent-no {
  margin-top: 3px;
  font-size: 11px;
  color: #8d98ad;
}

.status-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 3px 9px;
  border-radius: 7px;
  font-size: 12px;
  font-weight: 580;
  white-space: nowrap;
}

.status-badge i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: currentColor;
}

.status-badge.tone-processing {
  color: #3156e8;
  background: #edf2ff;
}

.status-badge.tone-warning {
  color: #c27a0a;
  background: #fff5e6;
}

.status-badge.tone-error {
  color: #d34646;
  background: #fdeeee;
}

.status-badge.tone-success {
  color: #12865c;
  background: #e7f8f1;
}

.status-badge.tone-info {
  color: #0c8f90;
  background: #e6f8f8;
}

.status-badge.tone-default {
  color: #66738d;
  background: #f1f4f9;
}

.time-text {
  font-size: 12.5px;
}

.guide-steps {
  display: flex;
  flex-direction: column;
  gap: 0;
}

.guide-step {
  display: flex;
  gap: 12px;
}

.guide-rail {
  width: 34px;
  flex: 0 0 34px;
  display: flex;
  flex-direction: column;
  align-items: center;
}

.guide-index {
  width: 34px;
  height: 34px;
  border-radius: 11px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 15px;
  flex: 0 0 34px;
}

.guide-line {
  width: 2px;
  flex: 1;
  min-height: 16px;
  background: linear-gradient(#dfe6f3, #eef2f8);
  margin: 4px 0;
}

.guide-copy {
  padding: 5px 0 18px;
  min-width: 0;
}

.guide-title {
  font-size: 13.5px;
  font-weight: 630;
  color: #253553;
  line-height: 1.4;
}

.guide-desc {
  margin-top: 3px;
  font-size: 12px;
  color: #8894aa;
  line-height: 1.55;
}

.guide-callout {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 13px;
  border-radius: 12px;
  background: linear-gradient(135deg, #eef2ff, #e9f7f8);
  border: 1px solid #dde7ff;
}

.callout-icon {
  width: 30px;
  height: 30px;
  flex: 0 0 30px;
  border-radius: 9px;
  background: #fff;
  color: #3156e8;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 3px 8px rgba(49, 86, 232, 0.12);
}

.callout-copy {
  min-width: 0;
  flex: 1;
}

.callout-title {
  font-size: 12.5px;
  font-weight: 640;
  color: #233658;
}

.callout-desc {
  margin-top: 2px;
  font-size: 11px;
  color: #7889a5;
  line-height: 1.45;
}

.guide-quiet {
  display: flex;
  align-items: flex-start;
  gap: 7px;
  padding: 11px 12px;
  border-radius: 10px;
  background: #f7f9fc;
  color: #7d8aa3;
  font-size: 11.5px;
  line-height: 1.55;
}

.guide-quiet :deep(.anticon) {
  color: #d99116;
  margin-top: 2px;
}

@media (max-width: 1240px) {
  .stats-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .hero-identity {
    flex-basis: 260px;
  }
}

@media (max-width: 1020px) {
  .dashboard-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 780px) {
  .hero-card {
    padding: 26px 22px;
    flex-direction: column;
    align-items: stretch;
  }
  .hero-identity {
    flex-basis: auto;
  }
  .recent-card {
    overflow-x: auto;
  }
}

@media (max-width: 520px) {
  .stats-grid {
    grid-template-columns: 1fr;
  }
  .hero-card {
    padding: 24px 19px;
    border-radius: 18px;
  }
  .hero-main p {
    font-size: 13px;
  }
}
</style>
