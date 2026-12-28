import { http } from '@/utils/request'
import type {
  CleanupArtifact,
  CleanupResult,
  CompareRequest,
  CompareResponse,
  CompareTask,
  CompareType,
  MigrationLog,
  MigrationRequest,
  MigrationResult,
  PrecheckResponse,
} from '@/types/db'

function comparePath(type: CompareType): string {
  if (type === 'STRUCTURE') {
    return '/db/migrate/structure/compare'
  }
  if (type === 'ROW_COUNT') {
    return '/db/migrate/row-count/compare'
  }
  return '/db/migrate/full-data/compare'
}

export function compareTables(type: CompareType, request: CompareRequest): Promise<CompareResponse> {
  return http.post<CompareResponse>(comparePath(type), request, { timeout: 0 })
}

export function getCompareTasks(page = 1, size = 20): Promise<CompareTask[]> {
  return http.get<CompareTask[]>('/db/migrate/tasks', { params: { page, size } })
}

export function precheckMigration(request: MigrationRequest): Promise<PrecheckResponse> {
  return http.post<PrecheckResponse>('/db/migrate/precheck', request, { timeout: 300000 })
}

export function executeMigration(request: MigrationRequest): Promise<MigrationResult> {
  return http.post<MigrationResult>('/db/migrate/execute', request, { timeout: 0 })
}

export function getMigrationLogs(page = 1, size = 20): Promise<MigrationLog[]> {
  return http.get<MigrationLog[]>('/db/migrate/logs', { params: { page, size } })
}

export function getCleanupArtifacts(connectionId: string): Promise<CleanupArtifact[]> {
  return http.get<CleanupArtifact[]>('/db/cleanup/artifacts', { params: { connectionId } })
}

export function cleanupArtifact(artifactId: string, confirmTableName: string): Promise<CleanupResult> {
  return http.post<CleanupResult>('/db/cleanup/drop', { artifactId, confirmTableName })
}
