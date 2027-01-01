import type { SourceCell } from './excelToSql'

export interface JsonTable {
  headers: string[]
  rows: SourceCell[][]
  recordCount: number
}

type JsonObject = Record<string, unknown>

function isPlainObject(value: unknown): value is JsonObject {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function parseObjectLine(line: string, lineNumber: number): JsonObject {
  let parsed: unknown
  try {
    parsed = JSON.parse(line)
  } catch {
    throw new Error(`第 ${lineNumber} 行不是合法 JSON`)
  }
  if (!isPlainObject(parsed)) throw new Error(`第 ${lineNumber} 行必须是 JSON 对象`)
  return parsed
}

/** 解析 JSON 数组、单个对象或 JSONL；只接受对象记录 */
export function parseJsonRecords(raw: string): JsonObject[] {
  const text = (raw ?? '').trim()
  if (!text) throw new Error('请输入 JSON 或 JSONL 内容')
  if (text.charCodeAt(0) === 0xfeff) return parseJsonRecords(text.slice(1))
  try {
    const parsed: unknown = JSON.parse(text)
    if (Array.isArray(parsed)) {
      if (!parsed.length) throw new Error('JSON 数组为空，没有可转换的记录')
      parsed.forEach((item, index) => {
        if (!isPlainObject(item)) throw new Error(`数组第 ${index + 1} 项必须是 JSON 对象`)
      })
      return parsed as JsonObject[]
    }
    if (isPlainObject(parsed)) return [parsed]
    throw new Error('顶层必须是 JSON 对象或对象数组')
  } catch (error) {
    if (error instanceof Error && error.message.startsWith('数组') || error instanceof Error && error.message.startsWith('顶层') || error instanceof Error && error.message.startsWith('JSON 数组为空')) {
      throw error
    }
  }
  const lines = text.split(/\r?\n/).map((line) => line.trim()).filter(Boolean)
  if (!lines.length) throw new Error('请输入 JSON 或 JSONL 内容')
  return lines.map((line, index) => parseObjectLine(line, index + 1))
}

function flattenObject(source: JsonObject, prefix: string, target: Record<string, string | null>): void {
  Object.keys(source).forEach((key) => {
    const path = prefix ? `${prefix}.${key}` : key
    const value = source[key]
    if (isPlainObject(value)) {
      flattenObject(value, path, target)
      return
    }
    if (value === null || value === undefined) {
      target[path] = null
    } else if (typeof value === 'string') {
      target[path] = value
    } else if (typeof value === 'number' || typeof value === 'boolean') {
      target[path] = String(value)
    } else {
      target[path] = JSON.stringify(value)
    }
  })
}

/** 将对象记录铺平为表头和行数据；嵌套对象用点路径，数组序列化为 JSON 文本 */
export function recordsToTable(records: JsonObject[]): JsonTable {
  const headers: string[] = []
  const seen = new Set<string>()
  const flattened = records.map((record) => {
    const flat: Record<string, string | null> = {}
    flattenObject(record, '', flat)
    Object.keys(flat).forEach((key) => {
      if (!seen.has(key)) {
        seen.add(key)
        headers.push(key)
      }
    })
    return flat
  })
  const rows: SourceCell[][] = flattened.map((flat) => headers.map((key) => (
    Object.prototype.hasOwnProperty.call(flat, key) ? flat[key] : null
  )))
  return { headers, rows, recordCount: records.length }
}

