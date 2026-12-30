import { describe, expect, it } from 'vitest'
import {
  parseJsonSafe, jsonToSheets, sheetToMatrix, columnWidths, describeShapeTree,
} from './jsonToSheets'

const SAMPLE = JSON.stringify({
  code: 1,
  data: {
    title: '示例',
    questionList: [
      { id: 1, context: '题1', optionList: [{ oid: 11, text: 'A' }, { oid: 12, text: 'B' }] },
      { id: 2, context: '题2', optionList: [] },
    ],
  },
})

describe('parseJsonSafe', () => {
  it('普通 JSON 正常解析', () => {
    const r = parseJsonSafe('{"a":1}')
    expect(r.ok).toBe(true)
    expect(r.data).toEqual({ a: 1 })
    expect(r.bigints).toEqual([])
  })
  it('超范围整数转为字符串保真', () => {
    const r = parseJsonSafe('{"id":588899076176306200}')
    expect(r.ok).toBe(true)
    expect((r.data as { id: string }).id).toBe('588899076176306200')
    expect(r.bigints).toEqual(['588899076176306200'])
  })
  it('字符串内的数字字面量不改写', () => {
    const r = parseJsonSafe('{"s":"12345678901234567890"}')
    expect((r.data as { s: string }).s).toBe('12345678901234567890')
  })
  it('非法 JSON 返回错误', () => {
    const r = parseJsonSafe('{"a":}')
    expect(r.ok).toBe(false)
    expect(r.error).not.toBeNull()
  })
})

describe('jsonToSheets', () => {
  it('对象数组拆出宽表，行数等于元素数', () => {
    const { sheets } = jsonToSheets([{ a: 1 }, { a: 2 }])
    const data = sheets.filter(s => s.kind === 'data')
    expect(data).toHaveLength(1)
    expect(data[0].rows).toHaveLength(2)
    // 根即数组时列名带容器前缀 root（源实现约定）
    expect(data[0].columns.map(c => c.name)).toContain('root.a')
  })
  it('嵌套对象数组按叶子路径拆表，祖先字段铺到根', () => {
    const { sheets } = jsonToSheets(parseJsonSafe(SAMPLE).data)
    const data = sheets.filter(s => s.kind === 'data')
    // questionList 内含对象数组 optionList，不是叶子；唯一叶子路径是 optionList
    expect(data).toHaveLength(1)
    const optionSheet = data[0]
    expect(optionSheet.path.includes('optionList')).toBe(true)
    expect(optionSheet.columns.map(c => c.name).some(n => n.includes('context'))).toBe(true)
    // 2 条选项 + 空 optionList 的题目 2 补 1 行（fillEmptyLeafRows 默认 true）= 3 行
    expect(optionSheet.rows).toHaveLength(3)
  })
  it('无对象数组时兜底输出 _meta', () => {
    const { sheets } = jsonToSheets({ a: 1, b: 'x' })
    expect(sheets.map(s => s.kind)).toContain('meta')
  })
  it('结构树与结构总览默认生成', () => {
    const { sheets } = jsonToSheets(parseJsonSafe(SAMPLE).data)
    expect(sheets.some(s => s.kind === 'struct')).toBe(true)
    expect(sheets.some(s => s.kind === 'overview')).toBe(true)
  })
  it('布尔值按中文输出', () => {
    const { sheets } = jsonToSheets([{ flag: true }], { booleanAs: 'cn' })
    const matrix = sheetToMatrix(sheets[0], 'cn')
    expect(matrix.rows[0]).toContainEqual({ t: 's', v: '是' })
  })
  it('列数超过告警阈值时产生 warn', () => {
    const wide: Record<string, number> = {}
    for (let i = 0; i < 1001; i++) wide['c' + i] = i
    const { warnings } = jsonToSheets([wide])
    expect(warnings.some(w => w.level === 'warn')).toBe(true)
  })
  it('columnWidths 与列数一一对应且限制在 8–48', () => {
    const { sheets } = jsonToSheets([{ a: 1, name: 'hello' }])
    const widths = columnWidths(sheets[0], 'text')
    expect(widths).toHaveLength(sheets[0].columns.length)
    for (const w of widths) {
      expect(w.wch).toBeGreaterThanOrEqual(8)
      expect(w.wch).toBeLessThanOrEqual(48)
    }
  })
})

describe('describeShapeTree', () => {
  it('产出 shape 路径、锁定键与可选键', () => {
    const shape = describeShapeTree(parseJsonSafe(SAMPLE).data)
    const paths = shape.nodes.map(n => n.path)
    expect(paths).toContain('$.data.questionList')
    expect(paths).toContain('$.data.questionList.optionList')
    expect(shape.lockedKeys).toContain('$.data.questionList')
    expect(shape.selectableKeys).toContain('$.data.questionList.context')
    expect(shape.tree).toHaveLength(1)
  })
  it('excluded 中的字段标记为不导出', () => {
    const shape = describeShapeTree(parseJsonSafe(SAMPLE).data, {
      excluded: ['$.data.questionList.context'],
    })
    const node = shape.nodes.find(n => n.path === '$.data.questionList.context')
    expect(node?.exported).toBe('否')
  })
})

