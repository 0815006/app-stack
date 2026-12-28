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
    if (response.config.responseType === 'blob' || response.config.responseType === 'arraybuffer') {
      return response
    }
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
  async put<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
    const response = await request.put<ApiResponse<T>>(url, data, config)
    return response.data.data
  },
  async delete<T = void>(url: string, config?: AxiosRequestConfig): Promise<T> {
    const response = await request.delete<ApiResponse<T>>(url, config)
    return response.data.data
  },
  async upload<T>(url: string, formData: FormData, config?: AxiosRequestConfig): Promise<T> {
    const response = await request.post<ApiResponse<T>>(url, formData, {
      ...config,
      headers: { ...config?.headers, 'Content-Type': 'multipart/form-data' },
    })
    return response.data.data
  },
  async download(url: string, data: unknown, config?: AxiosRequestConfig): Promise<DownloadResult> {
    try {
      const response = await request.post<Blob>(url, data, {
        ...config,
        responseType: 'blob',
        silent: true,
      })
      return {
        blob: response.data,
        fileName: fileNameFromDisposition(response.headers['content-disposition']),
      }
    } catch (error) {
      const candidate = error as ApiError & {
        response?: { status?: number; data?: Blob | ApiResponse<unknown> }
      }
      let message = candidate.message || '下载失败'
      const responseData = candidate.response?.data
      if (responseData instanceof Blob) {
        try {
          const payload = JSON.parse(await responseData.text()) as ApiResponse<unknown>
          message = payload.message || message
        } catch {
          // 非 JSON 错误响应沿用 Axios 的错误说明。
        }
      } else if (responseData && typeof responseData === 'object' && 'message' in responseData) {
        message = responseData.message || message
      }
      if (!config?.silent) {
        ElMessage.error(message)
      }
      const normalized = new Error(message) as ApiError
      normalized.code = candidate.code
      throw normalized
    }
  },
}

export interface DownloadResult {
  blob: Blob
  fileName: string
}

export async function streamPost(
  url: string,
  data: unknown,
  consume: (response: Response, fileName: string) => Promise<void>,
): Promise<void> {
  const token = readCookie('XSRF-TOKEN')
  const response = await fetch(`/api${url}`, {
    method: 'POST',
    credentials: 'same-origin',
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { 'X-XSRF-TOKEN': token } : {}),
    },
    body: JSON.stringify(data),
  })
  if (!response.ok) {
    let message = '下载失败'
    try {
      const payload = await response.json() as ApiResponse<unknown>
      message = payload.message || message
    } catch {
      // 非 JSON 错误响应保留默认说明。
    }
    if (response.status === 401) {
      unauthorizedHandler?.()
    }
    throw new Error(message)
  }
  await consume(response, fileNameFromDisposition(response.headers.get('content-disposition') || undefined))
}

function readCookie(name: string): string {
  const prefix = `${name}=`
  const item = document.cookie.split('; ').find((cookie) => cookie.startsWith(prefix))
  return item ? decodeURIComponent(item.slice(prefix.length)) : ''
}

function fileNameFromDisposition(value: string | undefined): string {
  if (!value) {
    return 'download.sql'
  }
  const utf8 = value.match(/filename\*=UTF-8''([^;]+)/i)
  if (utf8?.[1]) {
    return decodeURIComponent(utf8[1])
  }
  const plain = value.match(/filename="?([^";]+)"?/i)
  return plain?.[1] || 'download.sql'
}

export default request
