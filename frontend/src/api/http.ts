import axios, { type AxiosRequestConfig, type InternalAxiosRequestConfig } from 'axios'

export const TOKEN_KEY = 'procureflow_token'
export const USER_KEY = 'procureflow_user'

export class ApiError extends Error {
  status: number
  constructor(message: string, status: number) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

let unauthorizedHandler: (() => void) | null = null

export function setUnauthorizedHandler(handler: () => void) {
  unauthorizedHandler = handler
}

const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api',
  timeout: 20000,
  headers: { 'Content-Type': 'application/json' },
})

http.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

interface ApiEnvelope<T> {
  code: number
  message: string
  data: T
}

http.interceptors.response.use(
  (response) => response,
  (error) => {
    const status: number = error?.response?.status ?? 0
    const url: string = error?.config?.url ?? ''
    const serverMessage: string | undefined = error?.response?.data?.message
    let message = serverMessage
    if (!message) {
      if (error?.code === 'ECONNABORTED') {
        message = '请求超时，请稍后重试'
      } else if (status === 0) {
        message = '无法连接服务，请确认后端已启动'
      } else {
        message = '操作失败，请稍后重试'
      }
    }
    if (status === 401 && !url.endsWith('/auth/login')) {
      unauthorizedHandler?.()
    }
    return Promise.reject(new ApiError(message, status))
  },
)

async function unwrap<T>(promise: Promise<{ data: ApiEnvelope<T> }>): Promise<T> {
  const response = await promise
  if (response.data.code !== 0) {
    throw new ApiError(response.data.message || '请求失败', 0)
  }
  return response.data.data
}

export const api = {
  get<T>(url: string, config?: AxiosRequestConfig): Promise<T> {
    return unwrap(http.get<ApiEnvelope<T>>(url, config))
  },
  post<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
    return unwrap(http.post<ApiEnvelope<T>>(url, data, config))
  },
  put<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
    return unwrap(http.put<ApiEnvelope<T>>(url, data, config))
  },
  patch<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
    return unwrap(http.patch<ApiEnvelope<T>>(url, data, config))
  },
}

export function errorMessage(error: unknown): string {
  if (error instanceof Error) return error.message
  return '操作失败，请稍后重试'
}
