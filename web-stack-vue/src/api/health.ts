import { http } from '@/utils/request'

export function getHealth(): Promise<string> {
  return http.get<string>('/health', { silent: true })
}
