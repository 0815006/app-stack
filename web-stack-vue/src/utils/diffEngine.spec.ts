import { describe, expect, it } from 'vitest'
import {
  computeLineDiff, computeCharDiff, deepCompare, detectKeyOrderDiff,
  reorderByReference, validateJson, validateYaml, maskSensitiveContent,
  detectFileType, detectLineEnding, isLargeFile, splitLines, joinLines,
  generateNewFileName, countDiffs,
} from './diffEngine'

describe('computeLineDiff', () => {
  it('相同内容全部为 equal', () => {
    const rows = computeLineDiff(['a', 'b'], ['a', 'b'])
    expect(rows.map(r => r.type)).toEqual(['equal', 'equal'])
  })
  it('右侧独有行标记为 deleted', () => {
    const rows = computeLineDiff(['a'], ['a', 'b'])
    expect(rows[1]).toMatchObject({ type: 'deleted', rightLine: { number: 2, content: 'b' } })
  })
  it('左侧独有行标记为 added', () => {
    const rows = computeLineDiff(['a', 'x'], ['a'])
    expect(rows[1]).toMatchObject({ type: 'added', leftLine: { number: 2, content: 'x' } })
  })
  it('两侧不同行配对为 modified 且带字符差异', () => {
    const rows = computeLineDiff(['color: red'], ['color: blue'])
    expect(rows[0].type).toBe('modified')
    expect(rows[0].charDiffs?.some(s => s.type === 'added')).toBe(true)
    expect(rows[0].charDiffs?.some(s => s.type === 'removed')).toBe(true)
  })
  it('忽略换行后 CRLF 与 LF 判等', () => {
    // 原实现把 \r\n 归一为 \n（不删除换行符），因此两侧都带换行时判等
    const rows = computeLineDiff(['a\r\n'], ['a\n'], { ignoreLineEnding: true })
    expect(rows[0].type).toBe('equal')
  })
  it('忽略空白后空格数不同判等', () => {
    const rows = computeLineDiff(['a  b'], ['a b'], { ignoreWhitespace: true })
    expect(rows[0].type).toBe('equal')
  })
})

describe('computeCharDiff', () => {
  it('相同字符串返回单个 equal 片段', () => {
    expect(computeCharDiff('abc', 'abc')).toEqual([{ type: 'equal', value: 'abc' }])
  })
  it('差异片段可分别还原左右原文', () => {
    const segs = computeCharDiff('color: red', 'color: blue')
    const left = segs.filter(s => s.type !== 'added').map(s => s.value).join('')
    const right = segs.filter(s => s.type !== 'removed').map(s => s.value).join('')
    expect(left).toBe('color: red')
    expect(right).toBe('color: blue')
  })
  it('长行走前后缀简化分支', () => {
    const segs = computeCharDiff('a'.repeat(800) + 'X', 'a'.repeat(800) + 'Y')
    expect(segs.some(s => s.type === 'removed' && s.value.includes('X'))).toBe(true)
    expect(segs.some(s => s.type === 'added' && s.value.includes('Y'))).toBe(true)
  })
})

describe('deepCompare', () => {
  it('标量值不同必须报告差异', () => {
    expect(deepCompare({ a: 1 }, { a: 2 })).toEqual([
      { path: 'a', type: 'value-changed', left: 1, right: 2 },
    ])
  })
  it('新增与删除键', () => {
    expect(deepCompare({ a: 1 }, { a: 1, b: 2 })).toEqual([
      { path: 'b', type: 'added', left: undefined, right: 2 },
    ])
    expect(deepCompare({ a: 1, b: 2 }, { a: 1 })).toEqual([
      { path: 'b', type: 'removed', left: 2, right: undefined },
    ])
  })
  it('仅键序不同的对象无语义差异', () => {
    expect(deepCompare({ a: 1, b: 2 }, { b: 2, a: 1 })).toEqual([])
  })
  it('数组元素不同逐项报告', () => {
    expect(deepCompare([1, 2], [1, 3])).toEqual([
      { path: '[1]', type: 'value-changed', left: 2, right: 3 },
    ])
  })
})

describe('detectKeyOrderDiff / reorderByReference', () => {
  it('键序不同返回位置差异', () => {
    const diffs = detectKeyOrderDiff({ a: 1, b: 2 }, { b: 2, a: 1 })
    expect(diffs).toEqual(expect.arrayContaining([
      { key: 'a', leftPosition: 1, rightPosition: 2, targetPosition: 1 },
      { key: 'b', leftPosition: 2, rightPosition: 1, targetPosition: 2 },
    ]))
  })
  it('按参照键序重排并保留目标独有键', () => {
    const result = reorderByReference({ a: 1, b: 2 }, { b: 2, a: 1, c: 3 })
    expect(Object.keys(result as Record<string, unknown>)).toEqual(['a', 'b', 'c'])
  })
})

describe('校验与脱敏', () => {
  it('validateJson 合法/非法', () => {
    expect(validateJson('{"a":1}').valid).toBe(true)
    const bad = validateJson('{"a":}')
    expect(bad.valid).toBe(false)
    expect(bad.error).not.toBe('')
  })
  it('validateYaml Tab 缩进报错、一致缩进通过', () => {
    expect(validateYaml('a:\n\tb: 1').valid).toBe(false)
    expect(validateYaml('a:\n  b: 1\n  c: 2').valid).toBe(true)
  })
  it('maskSensitiveContent 脱敏 password 与 token', () => {
    expect(maskSensitiveContent('password=hunter2')).not.toContain('hunter2')
    expect(maskSensitiveContent('token: abc123')).not.toContain('abc123')
  })
})

describe('文件工具函数', () => {
  it('detectFileType 扩展名映射', () => {
    expect(detectFileType('a.json')).toBe('json')
    expect(detectFileType('b.yml')).toBe('yaml')
    expect(detectFileType('c.properties')).toBe('properties')
    expect(detectFileType('x.md')).toBe('markdown')
    expect(detectFileType('no-ext')).toBe('text')
  })
  it('detectLineEnding 识别 LF/CRLF/mixed', () => {
    expect(detectLineEnding('a\nb')).toBe('LF')
    expect(detectLineEnding('a\r\nb')).toBe('CRLF')
    expect(detectLineEnding('a\r\nb\nc')).toBe('mixed')
  })
  it('isLargeFile 阈值 5MB', () => {
    expect(isLargeFile(5 * 1024 * 1024)).toBe(false)
    expect(isLargeFile(5 * 1024 * 1024 + 1)).toBe(true)
  })
  it('splitLines/joinLines 换行归一与还原', () => {
    expect(splitLines('a\r\nb\rc\nd')).toEqual(['a', 'b', 'c', 'd'])
    expect(joinLines(['a', 'b'], 'CRLF')).toBe('a\r\nb')
  })
  it('generateNewFileName 带时间戳后缀', () => {
    expect(generateNewFileName('report.json')).toMatch(/^report-new\d{14}\.json$/)
    expect(generateNewFileName('noext')).toMatch(/^noext-new\d{14}$/)
  })
  it('countDiffs 统计各类型数量', () => {
    const rows = computeLineDiff(['a', 'x'], ['a', 'y', 'z'])
    expect(countDiffs(rows)).toMatchObject({ equal: 1 })
    expect(countDiffs(rows).added + countDiffs(rows).deleted + countDiffs(rows).modified).toBeGreaterThan(0)
  })
})

