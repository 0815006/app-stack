import { describe, expect, it } from 'vitest'
import { buildColumnMappings } from './excelToSql'
import { buildJsonPreview, buildJsonRecords, buildJsonText } from './excelToJson'

const fields = buildColumnMappings(
  ['工号', '金额', '备注'],
  [['00123', '12.50', '张三']],
)

describe('buildJsonRecords', () => {
  it('默认省略空字段，支持可选输出 null', () => {
    const rows = [['00123', '12.50', null]]
    const omit = buildJsonRecords(rows, { fields, emptyMode: 'omit' })
    expect(omit[0]).toEqual({ 工号: '00123', 金额: 12.5 })
    const withNull = buildJsonRecords(rows, { fields, emptyMode: 'null' })
    expect(withNull[0]).toEqual({ 工号: '00123', 金额: 12.5, 备注: null })
  })

  it('BIGINT 安全整数转 number，超长整数保留字符串，前导零保持字符串', () => {
    const idFields = buildColumnMappings(['id', 'bigId'], [['123', '12345678901234567890']])
    const records = buildJsonRecords([['123', '12345678901234567890']], { fields: idFields, emptyMode: 'omit' })
    expect(records[0].id).toBe(123)
    expect(records[0].bigId).toBe('12345678901234567890')
    const zeroFields = buildColumnMappings(['code'], [['00123']])
    const zero = buildJsonRecords([['00123']], { fields: zeroFields, emptyMode: 'omit' })
    expect(zero[0].code).toBe('00123')
  })
})

describe('buildJsonText 与 buildJsonPreview', () => {
  it('输出 JSON 数组与 JSONL', () => {
    const records = [{ a: 1 }, { a: 2 }]
    expect(JSON.parse(buildJsonText(records, 'json'))).toEqual(records)
    expect(buildJsonText(records, 'jsonl')).toBe('{"a":1}\n{"a":2}\n')
  })

  it('预览只取前 N 条', () => {
    const records = [{ a: 1 }, { a: 2 }, { a: 3 }]
    expect(JSON.parse(buildJsonPreview(records, 'json', 2))).toHaveLength(2)
  })
})

