import { defineStore } from 'pinia'
import { dashboardApi } from '@/api'
import { useAuthStore } from './auth'

export const useBadgeStore = defineStore('badges', {
  state: () => ({
    todoCount: 0,
    processedCount: 0,
    paymentActionCount: 0,
  }),
  actions: {
    reset() {
      this.todoCount = 0
      this.processedCount = 0
      this.paymentActionCount = 0
    },
    async refresh() {
      const auth = useAuthStore()
      if (!auth.token || !auth.user) return
      try {
        const summary = await dashboardApi.summary()
        this.todoCount = summary.todoCount
        this.processedCount = summary.processedCount
        this.paymentActionCount = summary.paymentActionCount
      } catch {
        // Badges are non-critical; pages surface their own errors.
      }
    },
  },
})
