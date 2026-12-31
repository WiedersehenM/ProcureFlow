import { api } from './http'
import type {
  ApprovalRecord,
  ApprovalRule,
  ApprovalTaskView,
  AuditLog,
  DashboardSummary,
  Department,
  LoginResponse,
  PageResult,
  PaymentCallbackLog,
  PaymentOrder,
  PaymentQueueItem,
  RequestDetail,
  RequestSavePayload,
  RequestStatus,
  RequestSummary,
  RuleSavePayload,
  UserProfile,
} from '@/types'

export interface PageQuery {
  page?: number
  size?: number
}

export const authApi = {
  login: (payload: { username: string; password: string }) => api.post<LoginResponse>('/auth/login', payload),
  me: () => api.get<UserProfile>('/auth/me'),
  logout: () => api.post<void>('/auth/logout'),
}

export const dashboardApi = {
  summary: () => api.get<DashboardSummary>('/dashboard/summary'),
}

export const metaApi = {
  departments: () => api.get<Department[]>('/meta/departments'),
}

export interface RequestListQuery extends PageQuery {
  status?: string
  keyword?: string
  dateFrom?: string
  dateTo?: string
}

export const requestApi = {
  listMine: (params: RequestListQuery) => api.get<PageResult<RequestSummary>>('/requests/mine', { params }),
  detail: (id: number) => api.get<RequestDetail>(`/requests/${id}`),
  create: (payload: RequestSavePayload) => api.post<RequestDetail>('/requests', payload),
  update: (id: number, payload: RequestSavePayload) => api.put<RequestDetail>(`/requests/${id}`, payload),
  submit: (id: number, version: number) => api.post<RequestDetail>(`/requests/${id}/submit`, { version }),
  withdraw: (id: number, version: number) => api.post<RequestDetail>(`/requests/${id}/withdraw`, { version }),
}

export const approvalApi = {
  todo: (params: PageQuery & { keyword?: string }) =>
    api.get<PageResult<ApprovalTaskView>>('/approvals/todo', { params }),
  history: (params: PageQuery & { keyword?: string }) =>
    api.get<PageResult<ApprovalTaskView>>('/approvals/history', { params }),
  decide: (taskId: number, payload: { action: 'APPROVE' | 'REJECT' | 'RETURN'; version: number; comment: string }) =>
    api.post<RequestDetail>(`/approvals/tasks/${taskId}/decision`, payload),
}

export const ruleApi = {
  list: () => api.get<ApprovalRule[]>('/approval-rules'),
  create: (payload: RuleSavePayload) => api.post<ApprovalRule>('/approval-rules', payload),
  update: (id: number, payload: RuleSavePayload) => api.put<ApprovalRule>(`/approval-rules/${id}`, payload),
  updateStatus: (id: number, payload: { enabled: boolean; version: number }) =>
    api.patch<ApprovalRule>(`/approval-rules/${id}/status`, payload),
}

export const paymentApi = {
  queue: (params: PageQuery & { status?: string; keyword?: string }) =>
    api.get<PageResult<PaymentQueueItem>>('/payments', { params }),
  initiate: (requestId: number) => api.post<PaymentOrder>(`/payments/requests/${requestId}`),
  retry: (paymentNo: string) => api.post<PaymentOrder>(`/payments/${paymentNo}/retry`),
  sync: (paymentNo: string) => api.post<PaymentOrder>(`/payments/${paymentNo}/sync`),
  callbacks: (paymentNo: string) => api.get<PaymentCallbackLog[]>(`/payments/${paymentNo}/callbacks`),
}

export interface AuditQuery extends PageQuery {
  action?: string
  requestId?: number
  keyword?: string
  dateFrom?: string
  dateTo?: string
}

export const auditApi = {
  search: (params: AuditQuery) => api.get<PageResult<AuditLog>>('/audit-logs', { params }),
}

export type { ApprovalRecord, RequestStatus }
