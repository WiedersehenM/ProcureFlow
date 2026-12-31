import dayjs from 'dayjs'

const currencyFormatter = new Intl.NumberFormat('zh-CN', {
  style: 'currency',
  currency: 'CNY',
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
})

export function formatMoney(value: number | string | null | undefined): string {
  const numeric = Number(value ?? 0)
  return currencyFormatter.format(Number.isFinite(numeric) ? numeric : 0)
}

export function formatAmount(value: number | string | null | undefined): string {
  const numeric = Number(value ?? 0)
  return numeric.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

export function formatDateTime(value: string | null | undefined): string {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '—'
}

export function formatTime(value: string | null | undefined): string {
  return value ? dayjs(value).format('HH:mm') : '—'
}

export function maskAccount(account: string | null | undefined): string {
  if (!account) return '—'
  const compact = account.replace(/\s/g, '')
  if (compact.length <= 4) return '**** ' + compact
  return '**** **** ' + compact.slice(-4)
}

export function moneyValue(value: number | string | null | undefined): number {
  return Number(value ?? 0)
}
