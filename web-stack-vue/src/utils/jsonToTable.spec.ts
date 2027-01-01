import { describe, expect, it } from 'vitest'
import { parseJsonRecords, recordsToTable } from './jsonToTable'

describe('parseJsonRecords', () => {
  it('支持对象数组、单对象与 JSONL', () => {
    expect(parseJsonRecords('[{"a":1},{"a":2}]')).toHaveLength(2)
    expect(parseJsonRecords('{"a":1}')).toEqual([{ a: 1 }])
    expect(parseJsonRecords('{"a":1}\n{"a":2}')).toHaveLength(2)
  })

  it('拒绝空内容、标量顶层和非对象数组项', () => {
    expect(() => parseJsonRecords('  ')).toThrow('请输入')
    expect(() => parseJsonRecords('123')).toThrow('顶层')
    expect(() => parseJsonRecords('[1,2]')).toThrow('数组第 1 项')
    expect(() => parseJsonRecords('{"a":1}\n{bad}')).toThrow('第 2 行')
  })
})

describe('recordsToTable', () => {
  it('铺平嵌套对象并用点路径命名，数组序列化为文本', () => {
    const table = recordsToTable([
      { id: 1, user: { name: '张三', tags: ['a', 'b'] } },
      { id: 2, user: { name: '李四', age: 20 } },
    ])
    expect(table.headers).toEqual(['id', 'user.name', 'user.tags', 'user.age'])
    expect(table.rows[0]).toEqual(['1', '张三', '["a","b"]', null])
    expect(table.rows[1]).toEqual(['2', '李四', null, '20'])
    expect(table.recordCount).toBe(2)
  })
})

