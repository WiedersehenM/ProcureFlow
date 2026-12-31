<template>
  <div class="pf-page">
    <div class="pf-page-heading">
      <div>
        <a-button type="link" class="back-link" @click="goBack"><ArrowLeftOutlined /> 返回</a-button>
        <h1 class="pf-page-title">{{ isEdit ? (isReturned ? '修改已退回的申请' : '编辑采购申请') : '新建采购申请' }}</h1>
        <p class="pf-page-subtitle">{{ isEdit ? '完善采购信息后保存修改，或直接重新提交进入审批。' : '填写清晰的采购需求与收款信息，提交后系统将自动匹配审批流程。' }}</p>
      </div>
      <div v-if="isEdit && current" class="edit-meta">
        <a-tag :color="tagColor(current.status)" class="status-tag">{{ REQUEST_STATUS_META[current.status]?.label }}</a-tag>
        <span class="pf-code pf-mono">{{ current.requestNo }}</span>
      </div>
    </div>

    <a-result v-if="loadError" status="warning" title="暂时无法编辑这份申请" :sub-title="loadError">
      <template #extra><a-button type="primary" @click="router.push({ name: 'requests' })">返回我的申请</a-button></template>
    </a-result>

    <a-spin v-else :spinning="loading">
      <div class="form-layout">
        <div class="form-main">
          <a-alert v-if="returnedNotice" type="warning" show-icon class="returned-alert" message="申请被退回，请根据审批意见修改后重新提交">
            <template #description>
              <div class="returned-detail">
                <div><strong>{{ returnedNotice.nodeName }}</strong> · {{ returnedNotice.actorName }}：{{ returnedNotice.comment || '请修改后重新提交' }}</div>
                <div class="returned-hint">重新提交后将按最新规则开启新一轮审批，之前的审批记录会完整保留。</div>
              </div>
            </template>
          </a-alert>

          <a-alert v-if="errors.length > 0" type="error" show-icon class="errors-alert" message="请先修正以下问题">
            <template #description><ul class="error-list"><li v-for="item in errors" :key="item">{{ item }}</li></ul></template>
          </a-alert>

          <a-form ref="formRef" :model="form" layout="vertical" :rules="rules" class="request-form">
            <section class="pf-card form-section">
              <div class="section-head">
                <div class="section-icon blue"><FileTextOutlined /></div>
                <div><h3>基本信息</h3><p>清晰说明采购的目的和使用场景，让审批人快速把握必要性。</p></div>
              </div>
              <a-row :gutter="20">
                <a-col :xs="24" :lg="16">
                  <a-form-item label="申请标题" name="title">
                    <a-input v-model:value="form.title" :maxlength="128" show-count placeholder="例如：研发部测试服务器与测试终端采购" />
                  </a-form-item>
                </a-col>
                <a-col :xs="24" :lg="8">
                  <a-form-item label="申请部门">
                    <a-input :value="auth.user?.departmentName || '未分配部门'" disabled><template #prefix><ApartmentOutlined /></template></a-input>
                  </a-form-item>
                </a-col>
              </a-row>
              <a-form-item label="采购用途 / 申请说明" name="purpose" required>
                <a-textarea v-model:value="form.purpose" :rows="4" :maxlength="1000" show-count placeholder="说明采购背景、使用场景、预算来源和必要性，例如：现有测试机资源不足，新项目需要 2 台服务器用于联调环境……" />
              </a-form-item>
            </section>

            <section class="pf-card form-section items-section">
              <div class="section-head section-head-pad">
                <div class="section-icon violet"><UnorderedListOutlined /></div>
                <div><h3>采购明细</h3><p>金额由数量 × 单价自动计算，提交后以后端核算结果为准。</p></div>
                <a-button type="primary" ghost class="add-item-top" @click="addItem"><PlusOutlined /> 添加明细</a-button>
              </div>
              <div class="items-scroll">
                <a-table :columns="itemColumns" :data-source="form.items" :pagination="false" row-key="key" class="item-table" size="middle">
                  <template #bodyCell="{ column, record, index }">
                    <template v-if="column.key === 'itemName'"><a-input v-model:value="record.itemName" :maxlength="128" placeholder="如：应用服务器" /></template>
                    <template v-else-if="column.key === 'specification'"><a-input v-model:value="record.specification" :maxlength="255" placeholder="配置、型号或说明（选填）" /></template>
                    <template v-else-if="column.key === 'unit'"><a-input v-model:value="record.unit" :maxlength="32" placeholder="台 / 套 / 批" /></template>
                    <template v-else-if="column.key === 'quantity'"><a-input-number v-model:value="record.quantity" :min="0.001" :precision="3" :step="1" placeholder="数量" style="width: 100%" /></template>
                    <template v-else-if="column.key === 'unitPrice'"><a-input-number v-model:value="record.unitPrice" :min="0.01" :precision="2" :step="100" placeholder="含税单价" prefix="¥" style="width: 100%" /></template>
                    <template v-else-if="column.key === 'subtotal'"><span class="pf-money subtotal">¥{{ formatAmount(lineSubtotal(record)) }}</span></template>
                    <template v-else-if="column.key === 'action'">
                      <a-tooltip title="删除该明细">
                        <a-button type="text" danger :disabled="form.items.length <= 1" @click="removeItem(Number(index))"><DeleteOutlined /></a-button>
                      </a-tooltip>
                    </template>
                  </template>
                </a-table>
              </div>
              <div class="items-footer">
                <a-button type="dashed" class="add-row-btn" @click="addItem"><PlusOutlined /> 继续添加采购明细</a-button>
                <div class="total-panel">
                  <div class="total-caption"><span>共 {{ form.items.length }} 项采购明细</span><span>预估合计</span></div>
                  <div class="total-amount">{{ formatMoney(totalAmount) }}</div>
                </div>
              </div>
            </section>

            <section class="pf-card pf-card-pad form-section">
              <div class="section-head">
                <div class="section-icon teal"><BankOutlined /></div>
                <div><h3>收款信息</h3><p>用于财务审核与出纳对公付款，请与供应商确认名称、开户行及账号准确无误。</p></div>
              </div>
              <a-row :gutter="20">
                <a-col :xs="24" :md="12">
                  <a-form-item label="收款方名称" name="payeeName" required>
                    <a-input v-model:value="form.payeeName" :maxlength="128" placeholder="对公收款主体全称，例如：云启科技（上海）有限公司" />
                  </a-form-item>
                </a-col>
                <a-col :xs="24" :md="12">
                  <a-form-item label="开户行" name="payeeBank" required>
                    <a-input v-model:value="form.payeeBank" :maxlength="128" placeholder="例如：招商银行上海张江支行" />
                  </a-form-item>
                </a-col>
                <a-col :xs="24" :md="12">
                  <a-form-item label="收款账号" name="payeeAccount" required>
                    <a-input v-model:value="form.payeeAccount" :maxlength="64" placeholder="请输入对公收款账号" class="pf-mono-input" />
                  </a-form-item>
                </a-col>
                <a-col :xs="24" :md="12">
                  <a-form-item label="币种">
                    <a-input value="人民币 CNY" disabled><template #prefix><TransactionOutlined /></template></a-input>
                  </a-form-item>
                </a-col>
              </a-row>
            </section>
          </a-form>
        </div>

        <aside class="form-side">
          <div class="pf-card side-card">
            <div class="side-eyebrow">SUBMISSION CHECKLIST</div>
            <h3 class="side-title">{{ isEdit ? '提交前确认' : '填写指引' }}</h3>
            <div class="check-list">
              <div class="check-item"><span class="check-dot"></span>标题明确，用途与采购背景清晰</div>
              <div class="check-item"><span class="check-dot"></span>明细的数量、单价与单位已核对</div>
              <div class="check-item"><span class="check-dot"></span>收款方名称、开户行、账号与合同一致</div>
            </div>
            <div class="side-total">
              <div class="side-total-label">本单预估合计</div>
              <div class="side-total-value">{{ formatMoney(totalAmount) }}</div>
              <div class="side-total-sub">{{ form.items.length }} 项采购明细 · CNY</div>
            </div>
            <div class="side-tip">
              <BulbOutlined />
              <span>提交时系统按部门与金额自动匹配审批规则并固化流程快照。后续管理员调整规则不影响本轮在途审批。</span>
            </div>
            <div class="side-actions">
              <a-button block size="large" type="primary" :loading="submitting" :disabled="savingDraft" @click="saveAndSubmit"><SendOutlined /> {{ submitLabel }}</a-button>
              <a-button block size="large" :loading="savingDraft" :disabled="submitting" @click="saveDraft"><SaveOutlined /> {{ isReturned ? '仅保存修改' : '保存为草稿' }}</a-button>
              <a-button block size="large" type="text" :disabled="savingDraft || submitting" @click="goBack">取消</a-button>
            </div>
          </div>
        </aside>
      </div>
    </a-spin>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import type { FormInstance } from 'ant-design-vue'
import {
  ApartmentOutlined, ArrowLeftOutlined, BankOutlined, BulbOutlined, DeleteOutlined, FileTextOutlined,
  PlusOutlined, SaveOutlined, SendOutlined, TransactionOutlined, UnorderedListOutlined,
} from '@ant-design/icons-vue'
import { requestApi } from '@/api'
import { errorMessage } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { useBadgeStore } from '@/stores/badges'
import type { ApprovalRecord, RequestDetail, RequestSavePayload } from '@/types'
import { REQUEST_STATUS_META } from '@/utils/constants'
import { formatAmount, formatMoney } from '@/utils/format'

interface EditableItem {
  key: string
  itemName: string
  specification: string
  unit: string
  quantity: number | null
  unitPrice: number | null
}

const auth = useAuthStore()
const badges = useBadgeStore()
const route = useRoute()
const router = useRouter()

let itemSeed = 0
function newItem(): EditableItem {
  itemSeed += 1
  return { key: `item-${Date.now()}-${itemSeed}`, itemName: '', specification: '', unit: '件', quantity: 1, unitPrice: null }
}

const form = reactive({
  title: '', purpose: '', payeeName: '', payeeBank: '', payeeAccount: '',
  items: [newItem()] as EditableItem[],
})
const rules = {
  title: [
    { required: true, message: '请输入申请标题', trigger: 'blur' },
    { max: 128, message: '申请标题不能超过 128 个字符', trigger: 'blur' },
  ],
}
const formRef = ref<FormInstance>()
const editingId = ref<number | null>(route.params.id ? Number(route.params.id) : null)
const isEdit = computed(() => editingId.value !== null)
const current = ref<RequestDetail | null>(null)
const loading = ref(false)
const loadError = ref('')
const errors = ref<string[]>([])
const savingDraft = ref(false)
const submitting = ref(false)
const isReturned = computed(() => current.value?.status === 'RETURNED')
const submitLabel = computed(() => (isReturned.value ? '重新提交审批' : '提交审批'))

const returnedNotice = computed<ApprovalRecord | null>(() => {
  if (!isReturned.value || !current.value) return null
  const records = current.value.approvalRecords.filter((item) => item.action === 'RETURN')
  return records.length > 0 ? records[records.length - 1] : null
})

const itemColumns = [
  { title: '物品名称 *', key: 'itemName', dataIndex: 'itemName', width: 162 },
  { title: '规格 / 说明', key: 'specification', dataIndex: 'specification', width: 172 },
  { title: '单位 *', key: 'unit', dataIndex: 'unit', width: 76 },
  { title: '数量 *', key: 'quantity', dataIndex: 'quantity', width: 104 },
  { title: '含税单价（元）*', key: 'unitPrice', dataIndex: 'unitPrice', width: 124 },
  { title: '小计', key: 'subtotal', width: 102, align: 'right' as const },
  { title: '', key: 'action', width: 44, align: 'center' as const },
]

const totalAmount = computed(() => {
  const cents = form.items.reduce((sum, item) => sum + Math.round((Number(item.quantity) || 0) * (Number(item.unitPrice) || 0) * 100), 0)
  return cents / 100
})

function lineSubtotal(item: EditableItem | Record<string, unknown>): number {
  const record = item as unknown as EditableItem
  return Math.round((Number(record.quantity) || 0) * (Number(record.unitPrice) || 0) * 100) / 100
}

function tagColor(status: string): string | undefined {
  const color = REQUEST_STATUS_META[status]?.color
  return !color || color === 'default' ? undefined : color
}

function addItem() {
  form.items.push(newItem())
}

function removeItem(index: number) {
  if (form.items.length <= 1) return
  form.items.splice(index, 1)
}

function goBack() {
  if (editingId.value) router.push({ name: 'request-detail', params: { id: editingId.value } })
  else router.push({ name: 'requests' })
}

async function loadDetail() {
  if (!editingId.value) return
  loading.value = true
  loadError.value = ''
  try {
    const detail = await requestApi.detail(editingId.value)
    if (!['DRAFT', 'RETURNED'].includes(detail.status)) {
      loadError.value = '只有草稿或已退回的申请可以编辑，当前申请已进入后续流程或已结束。'
      return
    }
    if (!detail.allowedActions.includes('EDIT')) {
      loadError.value = '只有申请人本人可以编辑该申请，或当前账号没有编辑权限。'
      return
    }
    current.value = detail
    form.title = detail.title
    form.purpose = detail.purpose || ''
    form.payeeName = detail.payeeName || ''
    form.payeeBank = detail.payeeBank || ''
    form.payeeAccount = detail.payeeAccount || ''
    form.items = detail.items.map((item) => ({
      key: `saved-${item.id}-${Math.random()}`,
      itemName: item.itemName,
      specification: item.specification || '',
      unit: item.unit || '件',
      quantity: Number(item.quantity),
      unitPrice: Number(item.unitPrice),
    }))
    if (form.items.length === 0) form.items = [newItem()]
  } catch (e) {
    loadError.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

function validateForm(forSubmit: boolean): boolean {
  const problems: string[] = []
  if (!form.title.trim()) problems.push('请填写申请标题')
  if (form.title.trim().length > 128) problems.push('申请标题不能超过 128 个字符')
  if (forSubmit && !form.purpose.trim()) problems.push('提交前请填写采购用途 / 申请说明')
  form.items.forEach((item, index) => {
    const row = index + 1
    if (!item.itemName.trim()) problems.push(`第 ${row} 行：请填写物品名称`)
    if (!item.unit.trim()) problems.push(`第 ${row} 行：请填写单位`)
    if (item.quantity === null || item.quantity === undefined || Number(item.quantity) <= 0) problems.push(`第 ${row} 行：数量必须大于 0`)
    if (item.unitPrice === null || item.unitPrice === undefined || Number(item.unitPrice) <= 0) problems.push(`第 ${row} 行：单价必须大于 0`)
  })
  if (forSubmit) {
    if (!form.payeeName.trim()) problems.push('提交前请填写收款方名称')
    if (!form.payeeBank.trim()) problems.push('提交前请填写开户行')
    if (!form.payeeAccount.trim()) problems.push('提交前请填写收款账号')
  }
  errors.value = problems
  if (problems.length > 0) {
    formRef.value?.validateFields(['title']).catch(() => undefined)
    message.warning(problems[0])
    window.scrollTo({ top: 0, behavior: 'smooth' })
    return false
  }
  return true
}

function buildPayload(): RequestSavePayload {
  return {
    title: form.title.trim(),
    purpose: form.purpose.trim(),
    payeeName: form.payeeName.trim(),
    payeeBank: form.payeeBank.trim(),
    payeeAccount: form.payeeAccount.trim(),
    items: form.items.map((item) => ({
      itemName: item.itemName.trim(),
      specification: item.specification.trim(),
      unit: item.unit.trim(),
      quantity: Number(item.quantity),
      unitPrice: Number(item.unitPrice),
    })),
    ...(editingId.value ? { version: current.value?.version } : {}),
  }
}

async function saveDraft() {
  if (savingDraft.value || submitting.value) return
  errors.value = []
  if (!validateForm(false)) return
  savingDraft.value = true
  try {
    const saved = editingId.value ? await requestApi.update(editingId.value, buildPayload()) : await requestApi.create(buildPayload())
    current.value = saved
    editingId.value = saved.id
    message.success(isReturned.value ? '修改已保存，可继续编辑或重新提交' : '草稿已保存')
    if (route.name === 'request-create') await router.replace({ name: 'request-edit', params: { id: saved.id } })
  } catch (e) {
    errors.value = [errorMessage(e)]
    message.error(errors.value[0])
    window.scrollTo({ top: 0, behavior: 'smooth' })
  } finally {
    savingDraft.value = false
  }
}

async function saveAndSubmit() {
  if (savingDraft.value || submitting.value) return
  errors.value = []
  if (!validateForm(true)) return
  submitting.value = true
  try {
    const saved = editingId.value ? await requestApi.update(editingId.value, buildPayload()) : await requestApi.create(buildPayload())
    current.value = saved
    editingId.value = saved.id
    const wasReturned = saved.status === 'RETURNED'
    const submitted = await requestApi.submit(saved.id, saved.version)
    current.value = submitted
    message.success(wasReturned ? '申请已重新提交，进入新一轮审批' : '采购申请已提交审批')
    badges.refresh()
    await router.replace({ name: 'request-detail', params: { id: submitted.id } })
  } catch (e) {
    errors.value = [errorMessage(e)]
    message.error(errors.value[0])
    window.scrollTo({ top: 0, behavior: 'smooth' })
  } finally {
    submitting.value = false
  }
}

onMounted(loadDetail)
</script>

<style scoped>
.back-link {
  padding: 0 !important;
  height: auto !important;
  color: #6d7b95 !important;
  font-size: 13px;
  margin-bottom: 8px;
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.back-link:hover { color: #3156e8 !important; }

.edit-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  padding-top: 28px;
}

.status-tag {
  border-radius: 7px;
  font-weight: 580;
  padding: 2px 10px;
}

.form-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 318px;
  gap: 20px;
  align-items: start;
}

.form-main {
  display: flex;
  flex-direction: column;
  gap: 18px;
  min-width: 0;
}

.returned-alert,
.errors-alert { border-radius: 14px; }

.returned-detail {
  font-size: 13px;
  line-height: 1.75;
  color: #8a5b0a;
}

.returned-hint {
  font-size: 12px;
  color: #a17324;
  margin-top: 3px;
}

.error-list {
  margin: 4px 0 0;
  padding-left: 18px;
  line-height: 1.85;
  font-size: 13px;
}

.form-section { padding: 24px 26px; }

.section-head {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 22px;
}

.section-head h3 {
  margin: 1px 0 0;
  font-size: 16.5px;
  font-weight: 680;
  color: #172541;
}

.section-head p {
  margin: 5px 0 0;
  font-size: 12.5px;
  color: #8a95aa;
  line-height: 1.55;
}

.section-icon {
  width: 38px;
  height: 38px;
  flex: 0 0 38px;
  border-radius: 11px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 17px;
}

.section-icon.blue { background: #eaf0ff; color: #3156e8; }
.section-icon.violet { background: #f1edff; color: #6d4de8; }
.section-icon.teal { background: #e6f8f8; color: #0d9292; }

.request-form :deep(.ant-form-item) { margin-bottom: 20px; }
.request-form :deep(.ant-form-item:last-child) { margin-bottom: 0; }

.items-section {
  overflow: hidden;
  padding-bottom: 24px;
}

.section-head-pad {
  padding: 24px 26px 0;
  align-items: center;
}

.section-head-pad > div:nth-child(2) { flex: 1; }

.add-item-top {
  border-radius: 9px;
  font-weight: 550;
}

.items-scroll {
  overflow-x: auto;
  border-top: 1px solid #eef1f7;
  border-bottom: 1px solid #eef1f7;
  margin-top: 20px;
}

.item-table { min-width: 764px; }
.item-table :deep(.ant-table),
.item-table :deep(.ant-table-container) { border-radius: 0; }

.item-table :deep(.ant-table-thead > tr > th) {
  background: #fafbfe;
  font-size: 12px;
  color: #77839a;
  font-weight: 600;
  padding-top: 11px;
  padding-bottom: 11px;
  border-bottom: 1px solid #eef1f7;
}

.item-table :deep(.ant-table-tbody > tr > td) {
  padding-top: 10px;
  padding-bottom: 10px;
  border-bottom: 1px solid #f0f2f7;
}

.item-table :deep(.ant-table-tbody > tr:last-child > td) { border-bottom: none; }

.item-table :deep(.ant-input),
.item-table :deep(.ant-input-number) {
  border-radius: 8px;
  font-size: 13px;
}

.subtotal {
  font-size: 13px;
  color: #25395c;
  white-space: nowrap;
}

.items-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  padding: 20px 26px 0;
  flex-wrap: wrap;
}

.add-row-btn {
  border-radius: 9px;
  color: #4c63a4;
  border-color: #cdd8f4;
  background: #fbfcff;
  height: 38px;
  padding: 0 16px;
  font-weight: 520;
}

.add-row-btn:hover {
  color: #3156e8 !important;
  border-color: #8ea7ff !important;
  background: #f5f8ff !important;
}

.total-panel {
  margin-left: auto;
  text-align: right;
  min-width: 225px;
}

.total-caption {
  display: flex;
  justify-content: space-between;
  gap: 26px;
  font-size: 12px;
  color: #8490a6;
}

.total-amount {
  margin-top: 3px;
  font-size: 26px;
  font-weight: 740;
  letter-spacing: -0.5px;
  color: #1b3cad;
  font-variant-numeric: tabular-nums;
}

.pf-mono-input :deep(input) {
  font-family: 'JetBrains Mono', 'Cascadia Code', Consolas, monospace;
  letter-spacing: 0.3px;
}

.form-side {
  position: sticky;
  top: 94px;
}

.side-card { padding: 24px 22px 18px; }

.side-eyebrow {
  font-size: 9.5px;
  letter-spacing: 1.7px;
  font-weight: 700;
  color: #8399e8;
}

.side-title {
  margin: 6px 0 16px;
  font-size: 18px;
  font-weight: 690;
  color: #172541;
}

.check-list {
  display: flex;
  flex-direction: column;
  gap: 11px;
  padding-bottom: 18px;
  border-bottom: 1px dashed #e3e9f3;
}

.check-item {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  font-size: 12.5px;
  color: #566580;
  line-height: 1.55;
}

.check-dot {
  width: 6px;
  height: 6px;
  flex: 0 0 6px;
  border-radius: 50%;
  margin-top: 6px;
  background: #6b83f0;
  box-shadow: 0 0 0 3px rgba(107, 131, 240, 0.14);
}

.side-total {
  margin-top: 18px;
  padding: 16px;
  border-radius: 14px;
  background: linear-gradient(135deg, #f4f7ff, #eef4ff);
  border: 1px solid #e1e9ff;
}

.side-total-label {
  font-size: 11.5px;
  color: #7385ae;
}

.side-total-value {
  margin-top: 5px;
  font-size: 25px;
  font-weight: 750;
  letter-spacing: -0.5px;
  color: #2444b7;
  font-variant-numeric: tabular-nums;
}

.side-total-sub {
  margin-top: 4px;
  font-size: 11px;
  color: #8a99b9;
}

.side-tip {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  margin-top: 16px;
  padding: 11px 12px;
  border-radius: 10px;
  background: #fffaf0;
  border: 1px solid #f9ecd4;
  color: #8b6a32;
  font-size: 11.5px;
  line-height: 1.68;
}

.side-tip :deep(.anticon) {
  margin-top: 3px;
  color: #d99116;
  flex: 0 0 auto;
}

.side-actions {
  display: flex;
  flex-direction: column;
  gap: 9px;
  margin-top: 19px;
}

.side-actions :deep(.ant-btn-lg) {
  height: 43px;
  border-radius: 10px;
  font-weight: 560;
}

@media (max-width: 1100px) {
  .form-layout { grid-template-columns: 1fr; }
  .form-side { position: static; order: -1; }
  .side-card { padding: 18px 20px 14px; }
  .check-list { display: none; }
  .side-title { margin-bottom: 10px; }
  .side-total { margin-top: 0; }
  .side-actions { flex-direction: row; flex-wrap: wrap; }
  .side-actions :deep(.ant-btn) { flex: 1 1 140px; width: auto; }
}

@media (max-width: 640px) {
  .form-section { padding: 19px 16px; }
  .section-head-pad { padding: 19px 16px 0; flex-wrap: wrap; }
  .items-footer { padding: 16px 16px 0; }
  .add-row-btn { width: 100%; }
  .total-panel { margin-left: 0; width: 100%; }
  .edit-meta { padding-top: 0; }
}
</style>
