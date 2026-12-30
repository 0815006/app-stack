export type DbDialect = 'MYSQL' | 'TDSQL' | 'POSTGRESQL' | 'GAUSSDB'
export type DbSecretPurpose = 'CREATE_CONNECTION' | 'UPDATE_CONNECTION' | 'TEST_CONNECTION'

export interface DbConnection {
  id: string
  alias: string
  dialect: DbDialect
  host: string
  port: number
  dbName?: string
  userName: string
  status: string
  createTime: string
  updateTime: string
}

export interface DbConnectionInput {
  alias: string
  dialect: DbDialect
  host: string
  port: number
  dbName?: string
  userName: string
  password?: string
}

export interface DbTestResult {
  success: boolean
  message: string
}

export interface DbTableInfo {
  name: string
  comment: string
}

export interface PageResponse<T> {
  items: T[]
  total: number
  page: number
  size: number
}

export interface TableSize {
  table: string
  rows?: number
  bytes?: number
}

export interface SizeResponse {
  items: TableSize[]
  mode: 'ESTIMATE' | 'EXACT'
}

export interface BackupLog {
  id: string
  connectionAlias: string
  dialect: DbDialect
  dbName: string
  action: 'EXPORT' | 'IMPORT'
  scope: string
  statType?: string
  fileName?: string
  objectSummary?: string
  rowCount?: number
  byteSize?: number
  status: string
  durationMs?: number
  errorMessage?: string
  createTime: string
}

export interface AnalyzeTable {
  table: string
  rows: number
  created: boolean
}

export interface AnalyzeFile {
  fileName: string
  bytes: number
  insertCount: number
  rowCount: number
  tables: AnalyzeTable[]
}

export interface AnalyzeResponse {
  files: AnalyzeFile[]
  totalBytes: number
  totalInserts: number
  totalRows: number
}

export interface ImportResult {
  files: number
  objects: number
  rows: number
  durationMs: number
  warnings: string[]
}

export type CompareType = 'STRUCTURE' | 'ROW_COUNT' | 'FULL_DATA'

export interface CompareRequest {
  sourceConnectionId: string
  sourceDb: string
  targetConnectionId: string
  targetDb: string
  tables: string[]
}

export interface CompareResultItem {
  table: string
  status: 'SAME' | 'DIFFERENT' | 'UNSUPPORTED' | 'ERROR'
  sourceExists: boolean
  targetExists: boolean
  structureDiff?: string
  sourceRows?: number
  targetRows?: number
  dataDiff?: string
  skipReason?: string
}

export interface CompareResponse {
  taskId: string
  type: CompareType
  items: CompareResultItem[]
}

export interface CompareTask {
  id: string
  sourceDb: string
  targetDb: string
  compareType: CompareType
  status: string
  createTime: string
}

export type MigrationMode = 'STRUCTURE' | 'DATA' | 'STRUCTURE_AND_DATA'

export interface MigrationRequest {
  sourceConnectionId: string
  sourceDb: string
  targetConnectionId: string
  targetDb: string
  tables: string[]
  mode: MigrationMode
  confirmDrop?: boolean
  confirmToken?: string
}

export interface PrecheckItem {
  table: string
  action: string
  message: string
}

export interface PrecheckResponse {
  items: PrecheckItem[]
  confirmToken: string
}

export interface MigrationResult {
  tables: number
  droppedTables: string[]
  createdTables: string[]
  rows: number
  durationMs: number
}

export interface MigrationLog {
  id: string
  connectionAlias: string
  dialect: DbDialect
  dbName: string
  action: string
  mode?: string
  tableSummary?: string
  droppedTables?: string
  status: string
  durationMs?: number
  errorMessage?: string
  createTime: string
}

export interface CleanupArtifact {
  id: string
  connectionId: string
  dbName: string
  tableName: string
  taskType: string
  taskId: string
  existsInTarget: boolean
  createTime: string
}

export interface CleanupResult {
  id: string
  status: string
  message: string
}
