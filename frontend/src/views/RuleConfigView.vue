<template>
  <div class="pf-page">
    <div class="pf-page-heading">
      <div>
        <h1 class="pf-page-title">审批规则</h1>
        <p class="pf-page-subtitle">按部门与金额区间自动匹配分级审批链；修改只影响新提交的申请，在途申请继续使用提交时的规则快照。</p>
      </div>
      <a-button type="primary" size="large" @click="openCreate"><PlusOutlined /> 新建审批规则</a-button>
    </div>

    <div class="rule-summary">
      <div class="rule-summary-card">
        <div class="rule-summary-icon blue"><ApartmentOutlined /></div>
        <div><div class="rule-summary-value">{{ rules.length }}</div><div class="rule-summary-label">已配置规则</div></div>
      </div>
      <div class="rule-summary-card">
        <div class="rule-summary-icon green"><CheckCircleOutlined /></div>
        <div><div class="rule-summary-value">{{ enabledCount }}</div><div class="rule-summary-label">当前启用</div></div>
      </div>
      <div class="rule-summary-tip"><InfoCircleOutlined /><span>金额区间为左闭右开 <code>[下限, 上限)</code>；部门专项规则优先于全部部门通用规则；同一部门启用中的规则区间不能重叠。</span></div>
    </div>

    <a-alert v-if="error" type="error" :message="error" show-icon closable class="rule-error" @close="error = ''" />

    <a-spin :spinning="loading">
      <div class="rule-grid">
        <article v-for="rule in rules" :key="rule.id" class="rule-card pf-card" :class="{ 'rule-disabled': !rule.enabled }">
          <div class="rule-head">
            <div class="rule-title-wrap">
              <div class="rule-icon"><ApartmentOutlined /></div>
              <div class="rule-title-text">
                <div class="rule-name">{{ rule.name }}</div>
                <div class="rule-tags">
                  <span class="dept-tag" :class="{ all: rule.departmentId === null }">{{ rule.departmentName || '全部部门' }}</span>
                  <span class="version-tag">v{{ rule.version }}</span>
                  <span class="updated-text">更新于 {{ formatDateTime(rule.updatedAt) }}</span>
                </div>
              </div>
            </div>
            <div class="rule-switch">
              <a-switch :checked="rule.enabled" :loading="togglingId === rule.id" size="small" @change="(checked: boolean | string | number) => toggleRule(rule, Boolean(checked))" />
              <span :class="{ on: rule.enabled }">{{ rule.enabled ? '已启用' : '已停用' }}</span>
            </div>
          </div>

          <div class="rule-range">
            <div class="rule-range-label">适用申请金额 <span>（含税合计）</span></div>
            <div class="rule-range-value">
              <span class="range-end">{{ formatMoney(rule.minAmount) }}</span>
              <span class="range-sep">—</span>
              <span class="range-end">{{ rule.maxAmount === null ? '不设上限' : formatMoney(rule.maxAmount) }}</span>
            </div>
          </div>

          <div class="rule-flow-label">审批流转顺序 <span>按节点依次审批</span></div>
          <div class="rule-flow">
            <template v-for="(node, index) in rule.nodes" :key="node.id ?? index">
              <div class="rule-node-chip">
                <span class="rule-node-index">{{ index + 1 }}</span>
                <div>
                  <div class="rule-node-name">{{ node.nodeName }}</div>
                  <div class="rule-node-role">{{ roleLabel(node.approverRole) }}</div>
                </div>
              </div>
              <ArrowRightOutlined v-if="index < rule.nodes.length - 1" class="rule-arrow" />
            </template>
          </div>

          <div class="rule-footer">
            <span class="rule-footer-info"><TeamOutlined /> 共 {{ rule.nodes.length }} 个审批节点</span>
            <a-button size="small" @click="openEdit(rule)"><EditOutlined /> 编辑规则</a-button>
          </div>
        </article>

        <button type="button" class="add-rule-card" @click="openCreate">
          <span class="add-rule-icon"><PlusOutlined /></span>
          <span class="add-rule-title">新建审批规则</span>
          <span class="add-rule-desc">为新的部门或金额区间配置审批链</span>
        </button>
      </div>
    </a-spin>

    <a-modal
      v-model:open="modalOpen"
      :title="editingId ? '编辑审批规则' : '新建审批规则'"
      :confirm-loading="saving"
      :ok-text="editingId ? '保存并生成新版本' : '创建规则'"
      :width="700"
      centered
      @ok="saveRule"
    >
      <div class="rule-modal-body">
        <a-alert v-if="formError" type="error" :message="formError" show-icon class="form-error" />
        <a-form layout="vertical" class="rule-form">
          <a-form-item label="规则名称" required>
            <a-input v-model:value="editor.name" :maxlength="128" placeholder="例如：研发部小额专项审批" />
          </a-form-item>
          <a-row :gutter="16">
            <a-col :xs="24" :sm="12">
              <a-form-item label="适用部门">
                <a-select v-model:value="editor.departmentId" :options="departmentOptions" allow-clear placeholder="全部部门通用" />
              </a-form-item>
            </a-col>
            <a-col :xs="24" :sm="12">
              <a-form-item label="启用状态">
                <div class="switch-row">
                  <a-switch v-model:checked="editor.enabled" />
                  <span>{{ editor.enabled ? '保存后立即参与匹配' : '先保存为停用状态' }}</span>
                </div>
              </a-form-item>
            </a-col>
          </a-row>
          <a-row :gutter="16">
            <a-col :xs="24" :sm="12">
              <a-form-item label="金额下限（含）" required>
                <a-input-number v-model:value="editor.minAmount" :min="0" :precision="2" :step="1000" placeholder="0.00" style="width: 100%" prefix="¥" />
              </a-form-item>
            </a-col>
            <a-col :xs="24" :sm="12">
              <a-form-item label="金额上限（不含）">
                <a-input-number v-model:value="editor.maxAmount" :min="0.01" :precision="2" :step="1000" placeholder="留空表示不设上限" style="width: 100%" prefix="¥" />
              </a-form-item>
            </a-col>
          </a-row>
          <div class="range-hint"><InfoCircleOutlined /> 金额区间为 <code>[下限, 上限)</code>，上限留空表示不设上限；同一部门启用中的规则区间不能重叠。</div>

          <div class="node-editor-head">
            <div><div class="node-editor-title">审批节点顺序</div><div class="node-editor-sub">任务按以下顺序依次流转，每个审批角色只能出现一次。</div></div>
            <a-button type="primary" ghost size="small" @click="addNode"><PlusOutlined /> 添加节点</a-button>
          </div>
          <div class="node-editors">
            <div v-for="(node, index) in editor.nodes" :key="node.key" class="node-editor-row">
              <div class="node-seq">{{ index + 1 }}</div>
              <a-select :value="node.approverRole" :options="roleOptions" style="width: 142px" @change="(value: unknown) => onRoleChange(node, String(value))" />
              <a-input v-model:value="node.nodeName" :maxlength="64" placeholder="节点名称" />
              <a-tooltip title="上移"><a-button type="text" size="small" :disabled="index === 0" @click="moveNode(index, -1)"><ArrowUpOutlined /></a-button></a-tooltip>
              <a-tooltip title="下移"><a-button type="text" size="small" :disabled="index === editor.nodes.length - 1" @click="moveNode(index, 1)"><ArrowDownOutlined /></a-button></a-tooltip>
              <a-tooltip title="移除"><a-button type="text" danger size="small" :disabled="editor.nodes.length <= 1" @click="removeNode(index)"><DeleteOutlined /></a-button></a-tooltip>
            </div>
          </div>
          <a-alert
            v-if="editingId"
            type="info"
            show-icon
            class="version-note"
            :message="`保存后将生成 v${(editingVersion || 0) + 1} 新版本；已在途申请仍使用各自提交时的规则快照，不受本次修改影响。`"
          />
        </a-form>
      </div>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import {
  ApartmentOutlined, ArrowDownOutlined, ArrowRightOutlined, ArrowUpOutlined, CheckCircleOutlined, DeleteOutlined,
  EditOutlined, InfoCircleOutlined, PlusOutlined, TeamOutlined,
} from '@ant-design/icons-vue'
import { metaApi, ruleApi } from '@/api'
import { errorMessage } from '@/api/http'
import type { ApprovalRule, Department, RuleSavePayload } from '@/types'
import { APPROVER_ROLE_OPTIONS, DEFAULT_NODE_NAME, roleLabel } from '@/utils/constants'
import { formatDateTime, formatMoney } from '@/utils/format'

interface EditableNode {
  key: string
  nodeName: string
  approverRole: string
}

const rules = ref<ApprovalRule[]>([])
const departments = ref<Department[]>([])
const loading = ref(false)
const error = ref('')
const togglingId = ref<number | null>(null)
const modalOpen = ref(false)
const saving = ref(false)
const editingId = ref<number | null>(null)
const editingVersion = ref<number | null>(null)
const formError = ref('')
let nodeSeed = 0

const editor = reactive({
  name: '',
  departmentId: null as number | null,
  minAmount: 0 as number | null,
  maxAmount: null as number | null,
  enabled: true,
  nodes: [] as EditableNode[],
})

const enabledCount = computed(() => rules.value.filter((rule) => rule.enabled).length)
const departmentOptions = computed(() => departments.value.map((d) => ({ value: d.id, label: d.name })))
const roleOptions = APPROVER_ROLE_OPTIONS.map((item) => ({ value: item.value, label: item.label }))

function newNode(role = 'DEPT_MANAGER'): EditableNode {
  nodeSeed += 1
  return { key: `node-${Date.now()}-${nodeSeed}`, nodeName: DEFAULT_NODE_NAME[role] || '', approverRole: role }
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    rules.value = await ruleApi.list()
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

async function loadDepartments() {
  try {
    departments.value = await metaApi.departments()
  } catch {
    // Rule list errors are displayed above; department lookup failure leaves only the "all departments" option.
  }
}

function resetEditor() {
  editor.name = ''
  editor.departmentId = null
  editor.minAmount = 0
  editor.maxAmount = null
  editor.enabled = true
  editor.nodes = [newNode()]
  formError.value = ''
}

function openCreate() {
  editingId.value = null
  editingVersion.value = null
  resetEditor()
  modalOpen.value = true
}

function openEdit(rule: ApprovalRule) {
  editingId.value = rule.id
  editingVersion.value = rule.version
  editor.name = rule.name
  editor.departmentId = rule.departmentId
  editor.minAmount = Number(rule.minAmount)
  editor.maxAmount = rule.maxAmount === null ? null : Number(rule.maxAmount)
  editor.enabled = rule.enabled
  editor.nodes = rule.nodes.map((node) => {
    nodeSeed += 1
    return { key: `node-${Date.now()}-${nodeSeed}`, nodeName: node.nodeName, approverRole: node.approverRole }
  })
  formError.value = ''
  modalOpen.value = true
}

function addNode() {
  const used = new Set(editor.nodes.map((node) => node.approverRole))
  const next = APPROVER_ROLE_OPTIONS.find((role) => !used.has(role.value))
  if (!next) {
    message.info('部门负责人、财务复核、财务负责人三种审批角色都已添加')
    return
  }
  editor.nodes.push(newNode(next.value))
}

function removeNode(index: number) {
  if (editor.nodes.length <= 1) return
  editor.nodes.splice(index, 1)
}

function moveNode(index: number, delta: number) {
  const target = index + delta
  if (target < 0 || target >= editor.nodes.length) return
  const [item] = editor.nodes.splice(index, 1)
  editor.nodes.splice(target, 0, item)
}

function onRoleChange(node: EditableNode, role: string) {
  const defaultNames = Object.values(DEFAULT_NODE_NAME)
  if (!node.nodeName.trim() || defaultNames.includes(node.nodeName.trim())) {
    node.nodeName = DEFAULT_NODE_NAME[role] || node.nodeName
  }
  node.approverRole = role
}

async function saveRule() {
  formError.value = ''
  if (!editor.name.trim()) { formError.value = '请填写规则名称'; return }
  if (editor.minAmount === null || editor.minAmount === undefined || Number(editor.minAmount) < 0) { formError.value = '请填写不小于 0 的金额下限'; return }
  if (editor.maxAmount !== null && editor.maxAmount !== undefined && Number(editor.maxAmount) <= Number(editor.minAmount)) {
    formError.value = '金额上限必须大于金额下限（区间为左闭右开）'
    return
  }
  if (editor.nodes.length === 0) { formError.value = '至少配置一个审批节点'; return }
  const used = new Set<string>()
  for (let i = 0; i < editor.nodes.length; i += 1) {
    const node = editor.nodes[i]
    if (!node.nodeName.trim()) { formError.value = `第 ${i + 1} 个审批节点缺少节点名称`; return }
    if (!APPROVER_ROLE_OPTIONS.some((role) => role.value === node.approverRole)) { formError.value = `第 ${i + 1} 个审批节点的角色无效`; return }
    if (used.has(node.approverRole)) { formError.value = '同一审批规则中，每个审批角色只能出现一次'; return }
    used.add(node.approverRole)
  }
  const payload: RuleSavePayload = {
    name: editor.name.trim(),
    departmentId: editor.departmentId ?? null,
    minAmount: Number(editor.minAmount),
    maxAmount: editor.maxAmount === null || editor.maxAmount === undefined ? null : Number(editor.maxAmount),
    nodes: editor.nodes.map((node) => ({ nodeName: node.nodeName.trim(), approverRole: node.approverRole })),
    enabled: editor.enabled,
    ...(editingId.value ? { version: editingVersion.value ?? undefined } : {}),
  }
  saving.value = true
  try {
    if (editingId.value) await ruleApi.update(editingId.value, payload)
    else await ruleApi.create(payload)
    message.success(editingId.value ? '规则已更新并生成新版本' : '审批规则已创建')
    modalOpen.value = false
    await load()
  } catch (e) {
    formError.value = errorMessage(e)
  } finally {
    saving.value = false
  }
}

async function toggleRule(rule: ApprovalRule, checked: boolean) {
  togglingId.value = rule.id
  try {
    await ruleApi.updateStatus(rule.id, { enabled: checked, version: rule.version })
    message.success(checked ? `已启用规则「${rule.name}」` : `已停用规则「${rule.name}」`)
    await load()
  } catch (e) {
    message.error(errorMessage(e))
    await load()
  } finally {
    togglingId.value = null
  }
}

onMounted(() => {
  load()
  loadDepartments()
})
</script>

<style scoped>
.rule-summary {
  display: grid;
  grid-template-columns: 190px 190px minmax(0, 1fr);
  gap: 14px;
  align-items: stretch;
}

.rule-summary-card {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 15px 17px;
  border-radius: 14px;
  background: #fff;
  border: 1px solid var(--pf-line);
  box-shadow: var(--pf-shadow);
}

.rule-summary-icon {
  width: 38px;
  height: 38px;
  flex: 0 0 38px;
  border-radius: 11px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 17px;
}
.rule-summary-icon.blue { background: #eaf0ff; color: #3156e8; }
.rule-summary-icon.green { background: #e7f8f1; color: #159a6b; }
.rule-summary-value { font-size: 22px; font-weight: 730; line-height: 1.15; color: #182a4a; font-variant-numeric: tabular-nums; }
.rule-summary-label { margin-top: 3px; font-size: 11.5px; color: #8591a8; }

.rule-summary-tip {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 15px 18px;
  border-radius: 14px;
  background: linear-gradient(135deg, #f8faff, #f2f7ff);
  border: 1px solid #e6edf9;
  color: #667792;
  font-size: 12.5px;
  line-height: 1.75;
}
.rule-summary-tip :deep(.anticon) { color: #5d77da; font-size: 16px; flex: 0 0 auto; }
.rule-summary-tip code,
.range-hint code {
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 11.5px;
  background: #e9efff;
  color: #3f5cc9;
  padding: 1px 5px;
  border-radius: 4px;
}

.rule-error { border-radius: 13px; }

.rule-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(390px, 1fr));
  gap: 17px;
  align-items: stretch;
}

.rule-card {
  padding: 21px 22px 16px;
  display: flex;
  flex-direction: column;
  transition: transform 0.18s ease, box-shadow 0.18s ease, opacity 0.18s ease;
}
.rule-card:hover { transform: translateY(-2px); box-shadow: 0 12px 30px rgba(22, 42, 92, 0.09); }
.rule-card.rule-disabled { background: #fbfcfe; box-shadow: none; }
.rule-card.rule-disabled .rule-range-value,
.rule-card.rule-disabled .rule-flow { opacity: 0.52; }

.rule-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; }
.rule-title-wrap { display: flex; align-items: flex-start; gap: 11px; min-width: 0; }
.rule-icon {
  width: 39px;
  height: 39px;
  flex: 0 0 39px;
  border-radius: 11px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 17px;
  color: #3156e8;
  background: linear-gradient(135deg, #eaf0ff, #f1edff);
}
.rule-title-text { min-width: 0; }
.rule-name { font-size: 15px; font-weight: 680; color: #172744; line-height: 1.45; letter-spacing: -0.1px; }
.rule-tags { display: flex; flex-wrap: wrap; align-items: center; gap: 6px 8px; margin-top: 6px; }
.dept-tag { font-size: 10.5px; font-weight: 590; color: #3156e8; background: #edf2ff; padding: 2px 7px; border-radius: 5px; }
.dept-tag.all { color: #0c8c8d; background: #e6f8f8; }
.version-tag { font-size: 10.5px; font-weight: 600; color: #6d55cf; background: #f1edff; padding: 2px 6px; border-radius: 5px; font-family: 'JetBrains Mono', Consolas, monospace; }
.updated-text { font-size: 10.5px; color: #9aa5b8; }

.rule-switch { display: flex; align-items: center; gap: 7px; flex: 0 0 auto; padding-top: 4px; }
.rule-switch span { font-size: 11.5px; color: #909bb0; white-space: nowrap; }
.rule-switch span.on { color: #11845a; font-weight: 560; }

.rule-range {
  margin-top: 17px;
  padding: 13px 15px;
  border-radius: 12px;
  background: #f7f9fd;
  border: 1px solid #eef2f8;
}
.rule-range-label { font-size: 11px; color: #8a96ab; }
.rule-range-label span { color: #a2acbc; }
.rule-range-value { display: flex; align-items: center; flex-wrap: wrap; gap: 7px; margin-top: 5px; color: #1d366e; font-size: 17px; font-weight: 720; letter-spacing: -0.2px; font-variant-numeric: tabular-nums; }
.range-sep { color: #a6b4cf; font-weight: 400; }

.rule-flow-label { margin-top: 17px; font-size: 11px; font-weight: 600; color: #7d8aa1; letter-spacing: 0.1px; }
.rule-flow-label span { font-weight: 400; color: #a1abbb; margin-left: 4px; }
.rule-flow { display: flex; flex-wrap: wrap; align-items: center; gap: 7px; margin-top: 9px; }
.rule-node-chip {
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 7px 10px 7px 8px;
  border-radius: 9px;
  background: #fff;
  border: 1px solid #e3eaf8;
  box-shadow: 0 3px 8px rgba(35, 64, 133, 0.045);
}
.rule-node-index {
  width: 19px;
  height: 19px;
  flex: 0 0 19px;
  border-radius: 6px;
  background: #eaf0ff;
  color: #3156e8;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 10px;
  font-weight: 700;
  font-family: 'JetBrains Mono', Consolas, monospace;
}
.rule-node-name { font-size: 11.5px; font-weight: 600; color: #304464; line-height: 1.35; white-space: nowrap; }
.rule-node-role { margin-top: 1px; font-size: 10px; color: #8a97ad; line-height: 1.35; }
.rule-arrow { color: #b2bfd6; font-size: 10px; flex: 0 0 auto; }

.rule-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: auto;
  padding-top: 16px;
}
.rule-footer-info { display: inline-flex; align-items: center; gap: 5px; font-size: 11px; color: #939eb2; }

.add-rule-card {
  min-height: 220px;
  border: 1.5px dashed #cfd9ee;
  border-radius: 16px;
  background: rgba(255, 255, 255, 0.45);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 5px;
  cursor: pointer;
  transition: all 0.18s ease;
  font-family: inherit;
}
.add-rule-card:hover { border-color: #7f99fa; background: #f7f9ff; box-shadow: 0 8px 24px rgba(49, 86, 232, 0.08); }
.add-rule-icon { width: 40px; height: 40px; border-radius: 12px; display: flex; align-items: center; justify-content: center; background: #eaf0ff; color: #3156e8; font-size: 17px; margin-bottom: 5px; }
.add-rule-title { font-size: 13.5px; font-weight: 620; color: #3a5079; }
.add-rule-desc { font-size: 11.5px; color: #93a0b6; }

.rule-modal-body { max-height: 67vh; overflow-y: auto; padding: 2px 3px 0; }
.form-error { margin-bottom: 14px; border-radius: 9px; }
.rule-form :deep(.ant-form-item) { margin-bottom: 16px; }
.rule-form :deep(.ant-form-item-label > label) { font-size: 12.5px; }
.switch-row { display: flex; align-items: center; gap: 9px; height: 38px; }
.switch-row span { font-size: 12px; color: #8090a8; }
.range-hint {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  margin: -3px 0 20px;
  padding: 9px 11px;
  border-radius: 9px;
  background: #f7f9fd;
  color: #8492aa;
  font-size: 11.5px;
  line-height: 1.65;
}
.range-hint :deep(.anticon) { margin-top: 3px; color: #7890e6; }
.node-editor-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; padding-bottom: 12px; border-bottom: 1px dashed #e5eaf3; }
.node-editor-title { font-size: 13.5px; font-weight: 650; color: #253858; }
.node-editor-sub { margin-top: 4px; font-size: 11.5px; color: #8c98ad; line-height: 1.55; }
.node-editors { display: flex; flex-direction: column; gap: 9px; margin: 14px 0 16px; }
.node-editor-row { display: flex; align-items: center; gap: 7px; }
.node-editor-row :deep(.ant-input) { border-radius: 8px; }
.node-seq { width: 26px; height: 26px; flex: 0 0 26px; display: flex; align-items: center; justify-content: center; border-radius: 8px; background: #eaf0ff; color: #3156e8; font-size: 11.5px; font-weight: 680; font-family: 'JetBrains Mono', Consolas, monospace; }
.version-note { border-radius: 9px; font-size: 12px; line-height: 1.7; }

@media (max-width: 900px) {
  .rule-summary { grid-template-columns: 1fr 1fr; }
  .rule-summary-tip { grid-column: 1 / -1; }
}

@media (max-width: 560px) {
  .rule-grid { grid-template-columns: 1fr; }
  .rule-summary { grid-template-columns: 1fr; }
  .rule-summary-tip { grid-column: auto; }
  .node-editor-row { flex-wrap: wrap; }
  .rule-modal-body { max-height: 62vh; }
}
</style>
