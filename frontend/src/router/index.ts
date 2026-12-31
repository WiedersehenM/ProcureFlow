import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

declare module 'vue-router' {
  interface RouteMeta {
    title?: string
    subtitle?: string
    public?: boolean
    permission?: string
    section?: string
  }
}

const router = createRouter({
  history: createWebHistory(),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: () => import('@/views/LoginView.vue'),
      meta: { title: '登录', public: true },
    },
    {
      path: '/',
      component: () => import('@/layouts/AppLayout.vue'),
      redirect: { name: 'dashboard' },
      children: [
        {
          path: 'dashboard',
          name: 'dashboard',
          component: () => import('@/views/DashboardView.vue'),
          meta: { title: '工作台', subtitle: '今天也有条不紊地推进每一笔采购', section: '概览' },
        },
        {
          path: 'requests',
          name: 'requests',
          component: () => import('@/views/RequestListView.vue'),
          meta: { title: '我的申请', subtitle: '跟踪你发起的每一笔采购申请', section: '采购协同' },
        },
        {
          path: 'requests/new',
          name: 'request-create',
          component: () => import('@/views/RequestFormView.vue'),
          meta: { title: '新建采购申请', subtitle: '填写采购明细与收款信息，提交后自动匹配审批流', permission: 'REQUEST_CREATE', section: '采购协同' },
        },
        {
          path: 'requests/:id(\\d+)',
          name: 'request-detail',
          component: () => import('@/views/RequestDetailView.vue'),
          meta: { title: '申请详情', section: '采购协同' },
        },
        {
          path: 'requests/:id(\\d+)/edit',
          name: 'request-edit',
          component: () => import('@/views/RequestFormView.vue'),
          meta: { title: '编辑采购申请', subtitle: '完善采购信息后保存草稿或重新提交', permission: 'REQUEST_CREATE', section: '采购协同' },
        },
        {
          path: 'approvals',
          name: 'approvals',
          component: () => import('@/views/ApprovalCenterView.vue'),
          meta: { title: '审批中心', subtitle: '处理流转到你的审批任务，留下清晰的意见记录', permission: 'REQUEST_APPROVE', section: '审批流转' },
        },
        {
          path: 'payments',
          name: 'payments',
          component: () => import('@/views/PaymentCenterView.vue'),
          meta: { title: '付款管理', subtitle: '对公付款执行、失败重试与回执对账', permission: 'PAYMENT_VIEW', section: '资金结算' },
        },
        {
          path: 'rules',
          name: 'rules',
          component: () => import('@/views/RuleConfigView.vue'),
          meta: { title: '审批规则', subtitle: '按部门与金额区间配置分级审批链', permission: 'RULE_MANAGE', section: '平台配置' },
        },
        {
          path: 'audit',
          name: 'audit',
          component: () => import('@/views/AuditLogView.vue'),
          meta: { title: '审计日志', subtitle: '每一次关键操作都留有可追溯的记录', permission: 'AUDIT_VIEW', section: '平台治理' },
        },
        {
          path: 'forbidden',
          name: 'forbidden',
          component: () => import('@/views/ForbiddenView.vue'),
          meta: { title: '无权访问', section: '概览' },
        },
      ],
    },
    {
      path: '/:pathMatch(.*)*',
      redirect: { name: 'dashboard' },
    },
  ],
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  if (to.meta.public) {
    if (to.name === 'login' && auth.token) return { name: 'dashboard' }
    return true
  }
  if (!auth.token) {
    return { name: 'login', query: to.fullPath && to.fullPath !== '/' ? { redirect: to.fullPath } : {} }
  }
  if (!auth.user) {
    try {
      await auth.fetchProfile()
    } catch {
      auth.clear()
      return { name: 'login', query: { redirect: to.fullPath } }
    }
  }
  if (to.meta.permission && !auth.hasPermission(to.meta.permission)) {
    return { name: 'forbidden' }
  }
  return true
})

router.afterEach((to) => {
  document.title = `${to.meta.title || 'ProcureFlow'} · ProcureFlow`
})

export default router
