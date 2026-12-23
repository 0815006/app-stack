import axios from 'axios'
import type { AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import { getCurrentEmpNo } from './currentUser'

interface ApiResponse<T> {
  code: number
  message: string
  data: T
}

interface ApiError extends Error {
  code?: number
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
    const empNo = getCurrentEmpNo()
    if (empNo) {
      config.headers['X-Emp-No'] = empNo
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
    if (!response.config.silent) {
      ElMessage.error(error.message)
    }
    return Promise.reject(error)
  },
  (error: ApiError & { config?: AxiosRequestConfig; response?: { data?: ApiResponse<unknown> } }) => {
    const message = error.response?.data?.message
      || (error.code === undefined ? error.message : '网络异常')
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
}

export default request
