import { http } from '@/utils/request'

export interface SystemInfo {
  loginIp: string
  serverTime: string
}

export function getSystemInfo(): Promise<SystemInfo> {
  return http.get<SystemInfo>('/system/info', { silent: true })
}
