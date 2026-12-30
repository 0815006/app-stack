import { http, streamPost } from '@/utils/request'
import type {
  AnalyzeResponse,
  BackupLog,
  ImportResult,
  PageResponse,
  SizeResponse,
} from '@/types/db'

export interface BackupExportRequest {
  connectionId: string
  dbName: string
  wholeDb: boolean
  tables: string[]
  includeStructure: boolean
  includeData: boolean
  includeIndexes: boolean
}

async function consumeDownload(response: Response, fileName: string): Promise<void> {
  const blob = await response.blob()
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = fileName
  document.body.appendChild(link)
  link.click()
  link.remove()
  window.setTimeout(() => URL.revokeObjectURL(url), 0)
}

export async function exportBackup(request: BackupExportRequest): Promise<void> {
  try {
    await streamPost('/db/backup/export', request, consumeDownload)
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') {
      return
    }
    throw error
  }
}

export async function exportExtraObjects(request: {
  connectionId: string
  dbName: string
  objectTypes: string[]
}): Promise<void> {
  try {
    await streamPost('/db/backup/export-extra', request, consumeDownload)
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') {
      return
    }
    throw error
  }
}

export function getBackupSize(request: {
  connectionId: string
  dbName: string
  tables: string[]
  mode: 'ESTIMATE' | 'EXACT'
}): Promise<SizeResponse> {
  return http.post<SizeResponse>('/db/backup/size', request, { timeout: 300000 })
}

export function listExtraObjects(connectionId: string, dbName: string, type: string): Promise<string[]> {
  return http.get<string[]>('/db/backup/extra-objects', { params: { connectionId, dbName, type } })
}

export function analyzeSqlFiles(files: File[]): Promise<AnalyzeResponse> {
  const formData = new FormData()
  files.forEach((file) => formData.append('files', file))
  return http.upload<AnalyzeResponse>('/db/backup/analyze', formData, { timeout: 300000 })
}

export function importSqlFiles(input: {
  connectionId: string
  mode: 'NEW_DATABASE' | 'EXISTING_DATABASE'
  targetDbName: string
  files: File[]
}): Promise<ImportResult> {
  const formData = new FormData()
  formData.append('connectionId', input.connectionId)
  formData.append('mode', input.mode)
  if (input.targetDbName) {
    formData.append('targetDbName', input.targetDbName)
  }
  input.files.forEach((file) => formData.append('files', file))
  return http.upload<ImportResult>('/db/backup/import', formData, { timeout: 0 })
}

export function getBackupLogs(page: number, size: number, action?: 'EXPORT' | 'IMPORT'): Promise<PageResponse<BackupLog>> {
  return http.get<PageResponse<BackupLog>>('/db/backup/logs', { params: { page, size, action } })
}
