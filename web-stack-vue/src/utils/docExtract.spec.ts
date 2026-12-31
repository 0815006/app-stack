import { describe, expect, it } from 'vitest'
import * as XLSX from 'xlsx'
import { excelToJson, excelToMarkdown, htmlToMarkdown } from './docExtract'

function buildWorkbook(sheets: Record<string, unknown[][]>): ArrayBuffer {
  const workbook = XLSX.utils.book_new()
  for (const [name, rows] of Object.entries(sheets)) {
    XLSX.utils.book_append_sheet(workbook, XLSX.utils.aoa_to_sheet(rows), name)
  }
  return XLSX.write(workbook, { type: 'array', bookType: 'xlsx' }) as ArrayBuffer
}

describe('excelToJson', () => {
  it('单 Sheet 输出数组 JSON，空单元格补空字符串', async () => {
    const buffer = buildWorkbook({
      数据: [
        ['名称', '数量'],
        ['甲', '1'],
        ['乙'],
      ],
    })
    const parsed = JSON.parse(await excelToJson(buffer)) as Array<Record<string, string>>
    expect(Array.isArray(parsed)).toBe(true)
    expect(parsed).toEqual([
      { 名称: '甲', 数量: '1' },
      { 名称: '乙', 数量: '' },
    ])
  })

  it('多 Sheet 按 Sheet 名包装为对象', async () => {
    const buffer = buildWorkbook({
      表一: [['a'], ['1']],
      表二: [['b'], ['2']],
    })
    const parsed = JSON.parse(await excelToJson(buffer)) as Record<string, unknown[]>
    expect(Object.keys(parsed)).toEqual(['表一', '表二'])
    expect(parsed['表一']).toEqual([{ a: '1' }])
    expect(parsed['表二']).toEqual([{ b: '2' }])
  })
})

describe('excelToMarkdown', () => {
  it('生成表头与分隔行，单元格换行替换为 <br>', async () => {
    const buffer = buildWorkbook({
      数据: [
        ['名称', '备注'],
        ['甲', '第一行\n第二行'],
      ],
    })
    const markdown = await excelToMarkdown(buffer)
    expect(markdown).toContain('| 名称 | 备注 |')
    expect(markdown).toContain('| --- | --- |')
    expect(markdown).toContain('| 甲 | 第一行<br>第二行 |')
  })

  it('多 Sheet 时每个表前加二级标题', async () => {
    const buffer = buildWorkbook({
      表一: [['a'], ['1']],
      表二: [['b'], ['2']],
    })
    const markdown = await excelToMarkdown(buffer)
    expect(markdown).toContain('## 表一')
    expect(markdown).toContain('## 表二')
  })
})

describe('htmlToMarkdown', () => {
  it('标题使用 ATX 风格、代码块使用围栏', async () => {
    const markdown = await htmlToMarkdown('<h1>标题</h1><pre><code>const a = 1</code></pre>')
    expect(markdown).toContain('# 标题')
    expect(markdown).toContain('```')
    expect(markdown).toContain('const a = 1')
  })

  it('移除图片', async () => {
    const markdown = await htmlToMarkdown('<p>前文</p><img src="a.png" alt="图"><p>后文</p>')
    expect(markdown).not.toContain('![')
    expect(markdown).toContain('前文')
    expect(markdown).toContain('后文')
  })
})
