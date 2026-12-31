export const ROLE_LABELS: Record<string, string> = {
  EMPLOYEE: '普通员工',
  DEPT_MANAGER: '部门负责人',
  FINANCE_REVIEWER: '财务复核',
  FINANCE_MANAGER: '财务负责人',
  CASHIER: '出纳',
  ADMIN: '系统管理员',
  SYSTEM: '系统',
}

export const APPROVER_ROLE_OPTIONS = [
  { value: 'DEPT_MANAGER', label: '部门负责人', defaultNodeName: '部门负责人审批' },
  { value: 'FINANCE_REVIEWER', label: '财务复核', defaultNodeName: '财务复核' },
  { value: 'FINANCE_MANAGER', label: '财务负责人', defaultNodeName: '财务负责人审批' },
]

export const DEFAULT_NODE_NAME: Record<string, string> = Object.fromEntries(
  APPROVER_ROLE_OPTIONS.map((item) => [item.value, item.defaultNodeName]),
)

export interface StatusMeta {
  label: string
  color: string
  tone: 'default' | 'processing' | 'warning' | 'error' | 'success' | 'info'
}

export const REQUEST_STATUS_META: Record<string, StatusMeta> = {
  DRAFT: { label: '草稿', color: 'default', tone: 'default' },
  PENDING_APPROVAL: { label: '审批中', color: 'blue', tone: 'processing' },
  RETURNED: { label: '已退回', color: 'orange', tone: 'warning' },
  REJECTED: { label: '已驳回', color: 'red', tone: 'error' },
  WITHDRAWN: { label: '已撤回', color: 'default', tone: 'default' },
  APPROVED: { label: '待付款', color: 'cyan', tone: 'info' },
  PAYING: { label: '付款中', color: 'processing', tone: 'processing' },
  PAYMENT_FAILED: { label: '付款失败', color: 'red', tone: 'error' },
  PAID: { label: '已付款', color: 'green', tone: 'success' },
}

export const PAYMENT_STATUS_META: Record<string, StatusMeta> = {
  PROCESSING: { label: '处理中', color: 'processing', tone: 'processing' },
  SUCCESS: { label: '付款成功', color: 'green', tone: 'success' },
  FAILED: { label: '付款失败', color: 'red', tone: 'error' },
}

export const TASK_STATUS_META: Record<string, StatusMeta> = {
  PENDING: { label: '待处理', color: 'processing', tone: 'processing' },
  APPROVED: { label: '已同意', color: 'green', tone: 'success' },
  REJECTED: { label: '已驳回', color: 'red', tone: 'error' },
  RETURNED: { label: '已退回', color: 'orange', tone: 'warning' },
  CANCELLED: { label: '已取消', color: 'default', tone: 'default' },
}

export const AUDIT_ACTION_META: Record<string, { label: string; color: string }> = {
  REQUEST_CREATED: { label: '创建申请草稿', color: 'blue' },
  REQUEST_UPDATED: { label: '修改申请内容', color: 'blue' },
  REQUEST_SUBMITTED: { label: '提交审批', color: 'geekblue' },
  REQUEST_RESUBMITTED: { label: '重新提交审批', color: 'geekblue' },
  REQUEST_WITHDRAWN: { label: '撤回申请', color: 'default' },
  APPROVAL_APPROVED: { label: '审批通过', color: 'green' },
  APPROVAL_REJECTED: { label: '审批驳回', color: 'red' },
  APPROVAL_RETURNED: { label: '退回修改', color: 'orange' },
  PAYMENT_INITIATED: { label: '发起付款', color: 'purple' },
  PAYMENT_RETRY: { label: '重试付款', color: 'purple' },
  PAYMENT_SUCCESS: { label: '付款成功', color: 'green' },
  PAYMENT_FAILED: { label: '付款失败', color: 'red' },
  PAYMENT_SYNC: { label: '主动对账', color: 'cyan' },
  PAYMENT_GATEWAY_ERROR: { label: '网关通信异常', color: 'orange' },
  RULE_CREATED: { label: '创建审批规则', color: 'blue' },
  RULE_UPDATED: { label: '修改审批规则', color: 'blue' },
  RULE_STATUS_CHANGED: { label: '启停审批规则', color: 'cyan' },
}

export const AUDIT_ACTION_OPTIONS = Object.entries(AUDIT_ACTION_META).map(([value, meta]) => ({
  value,
  label: meta.label,
}))

export function statusLabel(status: string | null | undefined): string {
  if (!status) return '—'
  return REQUEST_STATUS_META[status]?.label ?? PAYMENT_STATUS_META[status]?.label ?? status
}

export function roleLabel(role: string | null | undefined): string {
  if (!role) return '—'
  return ROLE_LABELS[role] ?? role
}

export function formatRoleList(roles: string | null | undefined): string {
  if (!roles) return ''
  return roles.split(',').map((role) => roleLabel(role.trim())).filter(Boolean).join(' / ')
}

export function actionLabel(action: string): string {
  return AUDIT_ACTION_META[action]?.label ?? action
}

export function decisionActionLabel(action: string): string {
  const map: Record<string, string> = { APPROVE: '同意', RETURN: '退回修改', REJECT: '驳回申请' }
  return map[action] ?? action
}

export function auditActionColor(action: string): string {
  return AUDIT_ACTION_META[action]?.color ?? 'default'
}
