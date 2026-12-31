import request, { http } from '@/utils/request'

export interface XmindFileInfo {
  fileName: string
  originalName: string
  fileSize: number
  createTime: string
  updateTime: string
}

export interface XmindFileSaved {
  fileName: string
  originalName: string
  fileSize: number
  updateTime: string
}

interface ApiErrorPayload {
  code: number
  message: string
}

export function listXmindFiles(): Promise<XmindFileInfo[]> {
  return http.get<XmindFileInfo[]>('/xmind/files')
}

export function uploadXmindFile(file: File): Promise<XmindFileSaved> {
  const formData = new FormData()
  formData.append('file', file)
  return http.upload<XmindFileSaved>('/xmind/upload', formData, { silent: true })
}

export function createXmindFile(fileName: string): Promise<XmindFileSaved> {
  return http.post<XmindFileSaved>('/xmind/file', { fileName }, { silent: true })
}

export function saveXmindFile(fileName: string, blob: Blob): Promise<XmindFileSaved> {
  const formData = new FormData()
  formData.append('file', blob, fileName)
  return http.put<XmindFileSaved>('/xmind/file/content', formData, {
    params: { fileName },
    silent: true,
    headers: { 'Content-Type': 'multipart/form-data' },
  })
}

export function deleteXmindFile(fileName: string): Promise<string> {
  return http.delete<string>('/xmind/file', { params: { fileName }, silent: true })
}

/** 下载 XMind 字节流；HTTP 200 的业务错误以 JSON 返回，需要主动识别。 */
export async function loadXmindBlob(fileName: string): Promise<Blob> {
  const response = await request.get<Blob>('/xmind/file/content', {
    params: { fileName },
    responseType: 'blob',
    silent: true,
  })
  const contentType = String(response.headers['content-type'] ?? '')
  if (contentType.includes('application/json')) {
    let payload: ApiErrorPayload | null = null
    try {
      payload = JSON.parse(await response.data.text()) as ApiErrorPayload
    } catch {
      payload = null
    }
    const error = new Error(payload?.message || '加载文件失败') as Error & { code?: number }
    error.code = payload?.code
    throw error
  }
  return response.data
}
