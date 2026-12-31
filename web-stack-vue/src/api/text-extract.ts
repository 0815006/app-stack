import request, { http } from '@/utils/request'

export interface TextExtractFileInfo {
  fileName: string
  originalName: string
  fileSize: number
  fileType: 'word' | 'excel'
  createTime: string
}

export interface TextExtractFileUploaded {
  fileName: string
  originalName: string
  fileSize: number
  fileType: 'word' | 'excel'
}

interface ApiErrorPayload {
  code: number
  message: string
}

export function uploadTextExtractFile(file: File): Promise<TextExtractFileUploaded> {
  const formData = new FormData()
  formData.append('file', file)
  return http.upload<TextExtractFileUploaded>('/text-extract/upload', formData)
}

export function listTextExtractFiles(): Promise<TextExtractFileInfo[]> {
  return http.get<TextExtractFileInfo[]>('/text-extract/files')
}

export function deleteTextExtractFile(fileName: string): Promise<string> {
  return http.delete<string>('/text-extract/file', { params: { fileName } })
}

/**
 * 下载文件字节流用于浏览器解析。
 * 后端业务错误以 JSON 返回（HTTP 200），arraybuffer 响应拦截器会直通，需在此识别并抛出。
 */
export async function loadTextExtractBuffer(fileName: string): Promise<ArrayBuffer> {
  const response = await request.get<ArrayBuffer>('/text-extract/file/content', {
    params: { fileName },
    responseType: 'arraybuffer',
    silent: true,
  })
  const contentType = String(response.headers['content-type'] ?? '')
  if (contentType.includes('application/json')) {
    let payload: ApiErrorPayload | null = null
    try {
      payload = JSON.parse(new TextDecoder().decode(response.data)) as ApiErrorPayload
    } catch {
      payload = null
    }
    const error = new Error(payload?.message || '加载文件失败') as Error & { code?: number }
    error.code = payload?.code
    throw error
  }
  return response.data
}
