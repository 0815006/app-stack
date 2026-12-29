import { http } from '@/utils/request'
import { encryptDbPassword } from '@/utils/dbCrypto'
import type { DbConnection, DbConnectionInput, DbSecretPurpose, DbTableInfo, DbTestResult } from '@/types/db'

interface ConnectionPayload {
  alias: string
  dialect: string
  host: string
  port: number
  dbName?: string
  userName: string
  passwordCipher?: string
  challengeToken?: string
}

async function buildPayload(input: DbConnectionInput, purpose?: DbSecretPurpose): Promise<ConnectionPayload> {
  const payload: ConnectionPayload = {
    alias: input.alias.trim(),
    dialect: input.dialect,
    host: input.host.trim(),
    port: input.port,
    dbName: input.dbName?.trim() || undefined,
    userName: input.userName.trim(),
  }
  if (input.password && purpose) {
    const encrypted = await encryptDbPassword(input.password, purpose)
    payload.passwordCipher = encrypted.passwordCipher
    payload.challengeToken = encrypted.challengeToken
  }
  return payload
}

export function listConnections(): Promise<DbConnection[]> {
  return http.get<DbConnection[]>('/db/connections')
}

export async function createConnection(input: DbConnectionInput): Promise<DbConnection> {
  if (!input.password) {
    throw new Error('请输入连接密码')
  }
  return http.post<DbConnection>('/db/connections', await buildPayload(input, 'CREATE_CONNECTION'))
}

export async function updateConnection(id: string, input: DbConnectionInput): Promise<DbConnection> {
  return http.put<DbConnection>(
    `/db/connections/${encodeURIComponent(id)}`,
    await buildPayload(input, input.password ? 'UPDATE_CONNECTION' : undefined),
  )
}

export function deleteConnection(id: string): Promise<void> {
  return http.delete(`/db/connections/${encodeURIComponent(id)}`)
}

export function testConnection(id: string): Promise<DbTestResult> {
  return http.post<DbTestResult>(`/db/connections/${encodeURIComponent(id)}/test`)
}

export async function testUnsavedConnection(input: DbConnectionInput): Promise<DbTestResult> {
  if (!input.password) {
    throw new Error('测试连接请输入密码')
  }
  const payload = await buildPayload(input)
  const encrypted = await encryptDbPassword(input.password || '', 'TEST_CONNECTION')
  payload.passwordCipher = encrypted.passwordCipher
  payload.challengeToken = encrypted.challengeToken
  return http.post<DbTestResult>('/db/connections/test', payload)
}

export function listDatabases(id: string): Promise<string[]> {
  return http.get<string[]>(`/db/connections/${encodeURIComponent(id)}/databases`)
}

export function listTables(id: string, dbName: string): Promise<string[]> {
  return http.get<string[]>(`/db/connections/${encodeURIComponent(id)}/tables`, { params: { dbName } })
}

export function listTableInfos(id: string, dbName: string): Promise<DbTableInfo[]> {
  return http.get<DbTableInfo[]>(`/db/connections/${encodeURIComponent(id)}/table-info`, { params: { dbName } })
}
