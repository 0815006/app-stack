import axios from 'axios'
import type { AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'

interface ApiResponse<T> {
  code: number
  message: string
  data: T
}

interface ApiError extends Error {
  code?: number
}

let unauthorizedHandler: (() => void) | null = null

export function setUnauthorizedHandler(handler: () => void): void {
  unauthorizedHandler = handler
}

declare module 'axios' {
  export interface AxiosRequestConfig {
    silent?: boolean
  }
}

const request = axios.create({
  baseURL: '/api',
  timeout: 15000,
  headers: {
    'Content-Type': 'application/json',
  },
})

request.interceptors.request.use(
  (config) => {
    const method = config.method?.toUpperCase()
    if (method && !['GET', 'HEAD', 'OPTIONS'].includes(method)) {
      const token = readCookie('XSRF-TOKEN')
      if (token) {
        config.headers['X-XSRF-TOKEN'] = token
      }
    }
    return config
  },
  (error: unknown) => Promise.reject(error),
)

request.interceptors.response.use(
  (response) => {
    const payload = response.data as ApiResponse<unknown>
    if (payload.code === 200) {
      return response
    }

    const error = new Error(payload.message || '请求失败') as ApiError
    error.code = payload.code
    if (payload.code === 40100 && !response.config.url?.endsWith('/auth/me')) {
      unauthorizedHandler?.()
    }
    if (!response.config.silent) {
      ElMessage.error(error.message)
    }
    return Promise.reject(error)
  },
  (error: ApiError & {
    config?: AxiosRequestConfig
    response?: { status?: number; data?: ApiResponse<unknown> }
  }) => {
    const message = error.response?.data?.message
      || (error.code === undefined ? error.message : '网络异常')
    if (error.response?.status === 401) {
      unauthorizedHandler?.()
    }
    if (!error.config?.silent) {
      ElMessage.error(message || '网络异常')
    }
    return Promise.reject(error)
  },
)

export const http = {
  async get<T>(url: string, config?: AxiosRequestConfig): Promise<T> {
    const response = await request.get<ApiResponse<T>>(url, config)
    return response.data.data
  },
  async post<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
    const response = await request.post<ApiResponse<T>>(url, data, config)
    return response.data.data
  },
}

function readCookie(name: string): string {
  const prefix = `${name}=`
  const item = document.cookie.split('; ').find((cookie) => cookie.startsWith(prefix))
  return item ? decodeURIComponent(item.slice(prefix.length)) : ''
}

export default request
