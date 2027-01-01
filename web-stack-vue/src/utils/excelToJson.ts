import type { ColumnMapping, ColumnSqlType, SourceCell } from './excelToSql'

export type JsonOutputFormat = 'json' | 'jsonl'
export type JsonEmptyMode = 'omit' | 'null'
export type JsonScalar = string | number | null

export interface JsonRecordOptions {
  fields: ColumnMapping[]
  emptyMode: JsonEmptyMode
}

function isEmptyCell(value: SourceCell | undefined): boolean {
  return value === null || value === undefined || value.trim() === ''
}

function convertValue(value: string, type: ColumnSqlType): JsonScalar {
  if (type === 'BIGINT') {
    const trimmed = value.trim()
    if (/^-?\d+$/.test(trimmed) && Number.isSafeInteger(Number(trimmed))) return Number(trimmed)
    return value
  }
  if (type === 'DECIMAL') {
    const trimmed = value.trim()
    if (/^-?\d+(?:\.\d+)?$/.test(trimmed)) {
      const numeric = Number(trimmed)
      if (Number.isFinite(numeric)) return numeric
    }
    return value
  }
  return value
}

export function buildJsonRecords(rows: SourceCell[][], options: JsonRecordOptions): Record<string, JsonScalar>[] {
  const fields = options.fields.filter((field) => field.include && field.targetName.trim() !== '')
  const records: Record<string, JsonScalar>[] = []
  rows.forEach((row) => {
    const record: Record<string, JsonScalar> = {}
    fields.forEach((field) => {
      const value = row[field.sourceIndex]
      const name = field.targetName.trim()
      if (isEmptyCell(value)) {
        if (options.emptyMode === 'null') record[name] = null
        return
      }
      record[name] = convertValue(value as string, field.type)
    })
    records.push(record)
  })
  return records
}

export function buildJsonText(records: Record<string, JsonScalar>[], format: JsonOutputFormat): string {
  if (format === 'jsonl') {
    if (!records.length) return ''
    return `${records.map((record) => JSON.stringify(record)).join('\n')}\n`
  }
  return `${JSON.stringify(records, null, 2)}\n`
}

export function buildJsonPreview(
  records: Record<string, JsonScalar>[],
  format: JsonOutputFormat,
  maxRecords: number,
): string {
  return buildJsonText(records.slice(0, Math.max(1, maxRecords)), format)
}

