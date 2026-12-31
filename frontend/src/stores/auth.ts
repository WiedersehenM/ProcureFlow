import { defineStore } from 'pinia'
import { authApi } from '@/api'
import { TOKEN_KEY, USER_KEY } from '@/api/http'
import type { UserProfile } from '@/types'

function storedUser(): UserProfile | null {
  try {
    const raw = localStorage.getItem(USER_KEY)
    return raw ? (JSON.parse(raw) as UserProfile) : null
  } catch {
    return null
  }
}

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem(TOKEN_KEY) || '',
    user: storedUser() as UserProfile | null,
  }),
  getters: {
    isAuthenticated: (state) => Boolean(state.token),
    roles: (state): string[] => state.user?.roles ?? [],
    permissions: (state): string[] => state.user?.permissions ?? [],
    hasPermission: (state) => (permission: string) => state.user?.permissions?.includes(permission) ?? false,
    hasRole: (state) => (role: string) => state.user?.roles?.includes(role) ?? false,
    primaryRoleLabel: (state) => {
      const map: Record<string, string> = {
        EMPLOYEE: '普通员工',
        DEPT_MANAGER: '部门负责人',
        FINANCE_REVIEWER: '财务复核',
        FINANCE_MANAGER: '财务负责人',
        CASHIER: '出纳',
        ADMIN: '系统管理员',
      }
      const role = state.user?.roles?.[0] ?? ''
      return map[role] ?? '平台用户'
    },
  },
  actions: {
    persist() {
      if (this.token) localStorage.setItem(TOKEN_KEY, this.token)
      else localStorage.removeItem(TOKEN_KEY)
      if (this.user) localStorage.setItem(USER_KEY, JSON.stringify(this.user))
      else localStorage.removeItem(USER_KEY)
    },
    async login(username: string, password: string) {
      const result = await authApi.login({ username, password })
      this.token = result.token
      this.user = result.user
      this.persist()
    },
    async fetchProfile() {
      this.user = await authApi.me()
      this.persist()
    },
    clear() {
      this.token = ''
      this.user = null
      this.persist()
    },
    async logout() {
      try {
        if (this.token) await authApi.logout()
      } catch {
        // The JWT is stateless; local cleanup is enough even if the server is unreachable.
      } finally {
        this.clear()
      }
    },
  },
})
