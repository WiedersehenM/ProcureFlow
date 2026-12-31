<template>
  <a-layout class="app-shell">
    <a-layout-sider
      v-model:collapsed="collapsed"
      :trigger="null"
      collapsible
      :width="244"
      :collapsed-width="isMobile ? 0 : 78"
      class="app-sider"
      @breakpoint="onBreakpoint"
    >
      <div class="brand" :class="{ 'brand-collapsed': collapsed }">
        <div class="brand-mark">
          <svg viewBox="0 0 64 64" aria-hidden="true">
            <path d="M18 19h17.5c7 0 12.5 4.9 12.5 11.5S42.5 42 35.5 42H27v7h-9V19zm9 8v7h8c2.3 0 4-1.5 4-3.5S37.3 27 35 27h-8z" fill="currentColor" />
          </svg>
        </div>
        <div v-if="!collapsed" class="brand-word">
          <div class="brand-name">ProcureFlow</div>
          <div class="brand-sub">企业采购审批平台</div>
        </div>
      </div>

      <div class="nav-scroll">
        <template v-if="!collapsed"><div class="nav-label">工作空间</div></template>
        <a-menu theme="dark" mode="inline" :selected-keys="[activeMenu]" class="app-menu" @click="onMenuClick">
          <a-menu-item key="dashboard">
            <template #icon><DashboardOutlined /></template>
            <span>工作台</span>
          </a-menu-item>
          <a-menu-item key="requests">
            <template #icon><FileTextOutlined /></template>
            <span>我的申请</span>
          </a-menu-item>
          <a-menu-item v-if="auth.hasPermission('REQUEST_APPROVE')" key="approvals">
            <template #icon><AuditOutlined /></template>
            <span>审批中心</span>
            <span v-if="!collapsed && badges.todoCount > 0" class="menu-badge">{{ badges.todoCount > 99 ? '99+' : badges.todoCount }}</span>
          </a-menu-item>
          <a-menu-item v-if="auth.hasPermission('PAYMENT_VIEW')" key="payments">
            <template #icon><BankOutlined /></template>
            <span>付款管理</span>
            <span v-if="!collapsed && auth.hasPermission('PAYMENT_EXECUTE') && badges.paymentActionCount > 0" class="menu-badge amber">{{ badges.paymentActionCount > 99 ? '99+' : badges.paymentActionCount }}</span>
          </a-menu-item>
        </a-menu>

        <template v-if="auth.hasPermission('RULE_MANAGE') || auth.hasPermission('AUDIT_VIEW')">
          <template v-if="!collapsed"><div class="nav-label nav-label-second">管理与治理</div></template>
          <a-menu theme="dark" mode="inline" :selected-keys="[activeMenu]" class="app-menu" @click="onMenuClick">
            <a-menu-item v-if="auth.hasPermission('RULE_MANAGE')" key="rules">
              <template #icon><ApartmentOutlined /></template>
              <span>审批规则</span>
            </a-menu-item>
            <a-menu-item v-if="auth.hasPermission('AUDIT_VIEW')" key="audit">
              <template #icon><HistoryOutlined /></template>
              <span>审计日志</span>
            </a-menu-item>
          </a-menu>
        </template>
      </div>

      <div v-if="!collapsed" class="sider-note">
        <div class="sider-note-icon"><SafetyCertificateOutlined /></div>
        <div class="sider-note-title">资金安全每一步</div>
        <div class="sider-note-text">付款状态由签名回调驱动，异常由主动对账补偿。</div>
      </div>
    </a-layout-sider>

    <a-layout class="main-column">
      <a-layout-header class="app-header">
        <div class="header-left">
          <a-button type="text" class="collapse-btn" aria-label="切换导航" @click="collapsed = !collapsed">
            <MenuUnfoldOutlined v-if="collapsed" />
            <MenuFoldOutlined v-else />
          </a-button>
          <div class="header-crumb">
            <span class="crumb-section">{{ route.meta.section || 'ProcureFlow' }}</span>
            <span class="crumb-sep">/</span>
            <span class="crumb-current">{{ route.meta.title || '工作台' }}</span>
          </div>
        </div>
        <div class="header-right">
          <div class="date-chip"><CalendarOutlined /><span>{{ todayText }}</span></div>
          <a-dropdown placement="bottomRight">
            <div class="user-chip">
              <a-avatar :size="36" class="user-avatar">{{ initial }}</a-avatar>
              <div class="user-meta">
                <div class="user-name">{{ auth.user?.displayName || '用户' }}</div>
                <div class="user-role">{{ auth.user?.departmentName || '—' }} · {{ auth.primaryRoleLabel }}</div>
              </div>
              <DownOutlined class="user-caret" />
            </div>
            <template #overlay>
              <a-menu @click="onUserMenu">
                <a-menu-item key="profile" disabled>
                  <div class="dropdown-profile">
                    <div class="dropdown-name">{{ auth.user?.displayName }} <span>@{{ auth.user?.username }}</span></div>
                    <div class="dropdown-email">{{ auth.user?.email || '未设置邮箱' }}</div>
                  </div>
                </a-menu-item>
                <a-menu-divider />
                <a-menu-item key="requests">我的采购申请</a-menu-item>
                <a-menu-item key="logout" danger><LogoutOutlined /> 退出登录</a-menu-item>
              </a-menu>
            </template>
          </a-dropdown>
        </div>
      </a-layout-header>

      <a-layout-content class="app-content">
        <div class="content-inner">
          <router-view v-slot="{ Component }">
            <transition name="pf-fade" mode="out-in">
              <component :is="Component" />
            </transition>
          </router-view>
        </div>
      </a-layout-content>
    </a-layout>
  </a-layout>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import dayjs from 'dayjs'
import {
  ApartmentOutlined,
  AuditOutlined,
  BankOutlined,
  CalendarOutlined,
  DashboardOutlined,
  DownOutlined,
  FileTextOutlined,
  HistoryOutlined,
  LogoutOutlined,
  MenuFoldOutlined,
  MenuUnfoldOutlined,
  SafetyCertificateOutlined,
} from '@ant-design/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { useBadgeStore } from '@/stores/badges'

const auth = useAuthStore()
const badges = useBadgeStore()
const route = useRoute()
const router = useRouter()

const collapsed = ref(false)
const isMobile = ref(false)
const todayText = computed(() => dayjs().format('YYYY年MM月DD日 dddd'))
const initial = computed(() => (auth.user?.displayName || 'P').slice(0, 1))
const activeMenu = computed(() => {
  const name = String(route.name || 'dashboard')
  if (name.startsWith('request')) return 'requests'
  return name
})

function onBreakpoint(broken: boolean) {
  isMobile.value = broken
  collapsed.value = broken
}

function onMenuClick(info: { key: string | number }) {
  const key = String(info.key)
  if (isMobile.value) collapsed.value = true
  if (route.name !== key) router.push({ name: key })
}

async function onUserMenu(info: { key: string | number }) {
  const key = String(info.key)
  if (key === 'profile') return
  if (key === 'logout') {
    await auth.logout()
    badges.reset()
    message.success('已安全退出登录')
    await router.replace({ name: 'login' })
    return
  }
  router.push({ name: key })
}

let media: MediaQueryList | null = null
function updateMobile(event: MediaQueryListEvent) {
  if (event.matches) {
    isMobile.value = true
    collapsed.value = true
  } else {
    isMobile.value = false
    collapsed.value = false
  }
}

onMounted(() => {
  media = window.matchMedia('(max-width: 992px)')
  if (media.matches) {
    isMobile.value = true
    collapsed.value = true
  }
  media.addEventListener('change', updateMobile)
  badges.refresh()
})

onBeforeUnmount(() => {
  media?.removeEventListener('change', updateMobile)
})

watch(
  () => route.name,
  () => {
    badges.refresh()
  },
)
</script>

<style scoped>
.app-shell {
  min-height: 100vh;
  background: #f3f5fb;
}

.app-sider {
  position: sticky !important;
  top: 0;
  height: 100vh;
  z-index: 30;
  overflow: hidden;
  background:
    radial-gradient(circle at 18% 8%, rgba(75, 117, 255, 0.22), transparent 30%),
    linear-gradient(180deg, #0b1b37 0%, #0e2042 52%, #0c1b38 100%) !important;
  box-shadow: 4px 0 24px rgba(10, 25, 55, 0.12);
}

.app-sider :deep(.ant-layout-sider-children) {
  display: flex;
  flex-direction: column;
  height: 100%;
  background: transparent;
}

.brand {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 25px 23px 21px;
  min-height: 88px;
}

.brand-collapsed {
  justify-content: center;
  padding-left: 0;
  padding-right: 0;
}

.brand-mark {
  width: 38px;
  height: 38px;
  flex: 0 0 38px;
  border-radius: 11px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  background: linear-gradient(135deg, #4b7bff, #7b5cff);
  box-shadow: 0 8px 20px rgba(50, 91, 255, 0.38);
}

.brand-mark svg {
  width: 31px;
  height: 31px;
}

.brand-name {
  color: #fff;
  font-size: 19px;
  font-weight: 740;
  letter-spacing: 0.1px;
  line-height: 1.15;
}

.brand-sub {
  color: rgba(202, 217, 246, 0.56);
  font-size: 10.5px;
  margin-top: 4px;
  letter-spacing: 0.7px;
}

.nav-scroll {
  flex: 1;
  overflow-y: auto;
  overflow-x: hidden;
  padding: 4px 0 12px;
}

.nav-label {
  padding: 10px 25px 8px;
  color: rgba(172, 193, 233, 0.46);
  font-size: 10.5px;
  letter-spacing: 1.5px;
  font-weight: 560;
}

.nav-label-second {
  margin-top: 14px;
}

.app-menu {
  background: transparent !important;
  border-inline-end: none !important;
  padding: 0 12px;
}

.app-menu :deep(.ant-menu-item) {
  height: 44px;
  line-height: 44px;
  margin-block: 4px;
  padding-left: 14px !important;
  border-radius: 10px;
  color: rgba(212, 224, 248, 0.76);
  font-size: 13.5px;
  font-weight: 500;
  transition: all 0.18s ease;
}

.app-menu :deep(.ant-menu-item .anticon) {
  font-size: 16px;
  color: rgba(179, 199, 237, 0.78);
}

.app-menu :deep(.ant-menu-item:hover) {
  color: #fff;
  background: rgba(255, 255, 255, 0.065);
}

.app-menu :deep(.ant-menu-item-selected) {
  color: #fff !important;
  background: linear-gradient(100deg, rgba(66, 108, 255, 0.95), rgba(99, 93, 245, 0.9)) !important;
  box-shadow: 0 8px 20px rgba(38, 73, 221, 0.34);
  font-weight: 600;
}

.app-menu :deep(.ant-menu-item-selected .anticon) {
  color: #fff;
}

.menu-badge {
  float: right;
  margin-top: 11px;
  min-width: 20px;
  height: 20px;
  padding: 0 6px;
  border-radius: 10px;
  line-height: 20px;
  text-align: center;
  font-size: 11px;
  font-weight: 650;
  color: #fff;
  background: #f26b5b;
  box-shadow: 0 2px 8px rgba(242, 107, 91, 0.36);
}

.menu-badge.amber {
  background: #f0a020;
  color: #231b07;
  box-shadow: 0 2px 8px rgba(240, 160, 32, 0.28);
}

.app-sider :deep(.ant-layout-sider-collapsed) .menu-badge {
  display: none;
}

.sider-note {
  margin: 12px 16px 20px;
  padding: 15px;
  border-radius: 13px;
  border: 1px solid rgba(142, 172, 255, 0.14);
  background: linear-gradient(145deg, rgba(89, 123, 255, 0.14), rgba(44, 190, 185, 0.07));
}

.sider-note-icon {
  width: 30px;
  height: 30px;
  border-radius: 9px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #8fe1db;
  background: rgba(104, 210, 202, 0.13);
  margin-bottom: 9px;
}

.sider-note-title {
  color: #f0f5ff;
  font-size: 12.5px;
  font-weight: 620;
}

.sider-note-text {
  margin-top: 4px;
  color: rgba(194, 212, 245, 0.58);
  font-size: 11px;
  line-height: 1.65;
}

.main-column {
  min-width: 0;
  background: transparent;
}

.app-header {
  height: 70px;
  line-height: normal;
  padding: 0 30px 0 14px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  background: rgba(255, 255, 255, 0.86);
  backdrop-filter: blur(16px);
  border-bottom: 1px solid rgba(229, 234, 245, 0.9);
  position: sticky;
  top: 0;
  z-index: 20;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.collapse-btn {
  width: 38px;
  height: 38px;
  color: #56647f;
  font-size: 17px;
}

.header-crumb {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12.5px;
  white-space: nowrap;
  overflow: hidden;
}

.crumb-section {
  color: #8b96ab;
}

.crumb-sep {
  color: #c3cbdb;
}

.crumb-current {
  color: #30405f;
  font-weight: 580;
  overflow: hidden;
  text-overflow: ellipsis;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 18px;
}

.date-chip {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: #758199;
  padding: 6px 11px;
  border-radius: 8px;
  background: #f6f8fc;
  white-space: nowrap;
}

.user-chip {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 5px 8px 5px 5px;
  border-radius: 12px;
  cursor: pointer;
  transition: background 0.16s ease;
}

.user-chip:hover {
  background: #f2f5fc;
}

.user-avatar {
  background: linear-gradient(135deg, #3156e8, #6d5df0) !important;
  font-weight: 650;
  font-size: 14px;
  box-shadow: 0 5px 12px rgba(49, 86, 232, 0.25);
}

.user-meta {
  line-height: 1.3;
}

.user-name {
  font-size: 13px;
  color: #21304d;
  font-weight: 630;
}

.user-role {
  font-size: 10.5px;
  color: #8994a9;
  margin-top: 2px;
}

.user-caret {
  font-size: 10px;
  color: #9ca7bb;
  margin-left: 2px;
}

.dropdown-profile {
  cursor: default;
  padding: 2px 0;
}

.dropdown-name {
  color: #1e2c47;
  font-size: 13.5px;
  font-weight: 620;
}

.dropdown-name span {
  font-weight: 400;
  color: #8994a9;
  font-size: 12px;
  margin-left: 4px;
}

.dropdown-email {
  color: #8b96ab;
  font-size: 11.5px;
  margin-top: 2px;
}

.app-content {
  padding: 26px 30px 38px;
  background:
    radial-gradient(circle at 96% 0%, rgba(65, 104, 232, 0.06), transparent 28%),
    #f3f5fb;
  min-height: calc(100vh - 70px);
}

.content-inner {
  width: 100%;
  max-width: 1520px;
  margin: 0 auto;
}

@media (max-width: 992px) {
  .app-header {
    padding: 0 14px;
  }
  .app-content {
    padding: 20px 16px 30px;
  }
  .date-chip {
    display: none;
  }
  .app-sider {
    position: fixed !important;
    left: 0;
    top: 0;
    bottom: 0;
  }
  .app-shell {
    padding-left: 0;
  }
}

@media (max-width: 620px) {
  .user-meta {
    display: none;
  }
  .user-caret {
    display: none;
  }
  .header-crumb {
    font-size: 11.5px;
  }
  .header-right {
    gap: 4px;
  }
  .app-content {
    padding: 18px 12px 28px;
  }
}
</style>
