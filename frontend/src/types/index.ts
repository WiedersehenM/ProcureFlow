export interface UserProfile {
  id: number
  username: string
  displayName: string
  email: string | null
  departmentId: number | null
  departmentName: string | null
  roles: string[]
  permissions: string[]
}

export interface LoginResponse {
  token: string
  expiresInSeconds: number
  user: UserProfile
}

export type RequestStatus =
  | 'DRAFT'
  | 'PENDING_APPROVAL'
  | 'RETURNED'
  | 'REJECTED'
  | 'WITHDRAWN'
  | 'APPROVED'
  | 'PAYING'
  | 'PAYMENT_FAILED'
  | 'PAID'

export type PaymentStatus = 'PROCESSING' | 'SUCCESS' | 'FAILED'

export interface RequestSummary {
  id: number
  requestNo: string
  title: string
  status: RequestStatus
  departmentId: number
  departmentName: string
  applicantId: number
  applicantName: string
  totalAmount: number
  currency: string
  currentNodeName: string | null
  submissionRound: number
  version: number
  paymentStatus: PaymentStatus | null
  paymentNo: string | null
  paymentAttemptNo: number | null
  submittedAt: string | null
  approvedAt: string | null
  paidAt: string | null
  createdAt: string
  updatedAt: string
}

export interface RequestItem {
  id?: number
  lineNo?: number
  itemName: string
  specification: string
  unit: string
  quantity: number
  unitPrice: number
  subtotal?: number
}

export interface RequestItemPayload {
  itemName: string
  specification: string
  unit: string
  quantity: number
  unitPrice: number
}

export interface RequestSavePayload {
  title: string
  purpose: string
  payeeName: string
  payeeBank: string
  payeeAccount: string
  items: RequestItemPayload[]
  version?: number
}

export interface RuleNodeSnapshot {
  nodeOrder: number
  nodeName: string
  approverRole: string
}

export interface RuleSnapshot {
  ruleId: number
  ruleName: string
  ruleVersion: number
  nodes: RuleNodeSnapshot[]
}

export interface ApprovalTask {
  id: number
  requestId: number
  roundNo: number
  nodeOrder: number
  nodeName: string
  requiredRole: string
  assigneeId: number | null
  status: 'PENDING' | 'APPROVED' | 'REJECTED' | 'RETURNED' | 'CANCELLED'
  comment: string | null
  actedBy: number | null
  actedAt: string | null
  createdAt: string
  updatedAt: string
}

export interface ApprovalRecord {
  id: number
  requestId: number
  taskId: number
  roundNo: number
  nodeOrder: number
  nodeName: string
  actorId: number
  actorName: string
  actorRole: string
  action: 'APPROVE' | 'REJECT' | 'RETURN'
  comment: string | null
  createdAt: string
}

export interface AuditLog {
  id: number
  requestId: number | null
  entityType: string
  entityId: number | null
  action: string
  actorId: number | null
  actorName: string
  actorRole: string | null
  detail: string | null
  traceId: string | null
  createdAt: string
}

export interface PaymentOrder {
  id: number
  paymentNo: string
  requestId: number
  amount: number
  payeeName: string
  payeeBank: string
  payeeAccount: string
  status: PaymentStatus
  attemptNo: number
  maxAttempts: number
  failureCode: string | null
  failureReason: string | null
  lastError: string | null
  lastCheckedAt: string | null
  initiatedBy: number
  completedAt: string | null
  version: number
  createdAt: string
  updatedAt: string
}

export interface RequestDetail {
  id: number
  requestNo: string
  title: string
  purpose: string
  departmentId: number
  departmentName: string
  applicantId: number
  applicantName: string
  applicantUsername: string
  totalAmount: number
  currency: string
  status: RequestStatus
  currentNodeOrder: number | null
  currentNodeName: string | null
  currentApproverRole: string | null
  ruleId: number | null
  ruleVersion: number | null
  ruleSnapshot: RuleSnapshot | null
  submissionRound: number
  version: number
  payeeName: string
  payeeBank: string
  payeeAccount: string
  submittedAt: string | null
  approvedAt: string | null
  paidAt: string | null
  createdAt: string
  updatedAt: string
  items: RequestItem[]
  tasks: ApprovalTask[]
  approvalRecords: ApprovalRecord[]
  timeline: AuditLog[]
  payment: PaymentOrder | null
  allowedActions: string[]
}

export interface PageResult<T> {
  items: T[]
  total: number
  page: number
  size: number
  pages: number
}

export interface ApprovalTaskView {
  id: number
  requestId: number
  requestNo: string
  title: string
  departmentName: string
  applicantName: string
  totalAmount: number
  currency: string
  nodeName: string
  nodeOrder: number
  roundNo: number
  requiredRole: string
  taskStatus: string
  comment: string | null
  actedAt: string | null
  submittedAt: string
}

export interface RuleNode {
  id?: number
  nodeOrder: number
  nodeName: string
  approverRole: string
}

export interface ApprovalRule {
  id: number
  name: string
  departmentId: number | null
  departmentName: string | null
  minAmount: number
  maxAmount: number | null
  enabled: boolean
  version: number
  nodes: RuleNode[]
  createdAt: string
  updatedAt: string
}

export interface RuleSavePayload {
  name: string
  departmentId: number | null
  minAmount: number
  maxAmount: number | null
  nodes: { nodeName: string; approverRole: string }[]
  enabled: boolean
  version?: number
}

export interface PaymentQueueItem {
  paymentId: number | null
  paymentNo: string | null
  requestId: number
  requestNo: string
  title: string
  departmentName: string
  applicantName: string
  purpose: string
  amount: number
  requestStatus: RequestStatus
  approvedAt: string | null
  payeeName: string
  payeeBank: string
  payeeAccount: string
  paymentStatus: PaymentStatus | null
  attemptNo: number | null
  maxAttempts: number | null
  failureCode: string | null
  failureReason: string | null
  lastError: string | null
  lastCheckedAt: string | null
  completedAt: string | null
  paymentCreatedAt: string | null
  paymentUpdatedAt: string | null
}

export interface PaymentCallbackLog {
  id: number
  eventId: string | null
  paymentNo: string | null
  rawPayload: string | null
  signatureValid: number
  processStatus: string
  resultMessage: string | null
  origin: string
  traceId: string | null
  receivedAt: string
  processedAt: string | null
}

export interface DashboardSummary {
  myStatusCounts: Record<RequestStatus, number>
  myTotalCount: number
  myActiveAmount: number
  todoCount: number
  processedCount: number
  paymentActionCount: number
  recentRequests: RequestSummary[]
}

export interface Department {
  id: number
  code: string
  name: string
}
