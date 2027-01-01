import { describe, expect, it } from 'vitest'
import * as XLSX from 'xlsx'
import {
  MAX_FILE_BYTES,
  decodeCsvBytes,
  detectCsvDelimiter,
  matrixFromCsvText,
  parseWorkbookFile,
} from './excelFile'

describe('CSV 解码', () => {
  it('解码带 BOM 的 UTF-8', () => {
    const text = '姓名,年龄'
    const utf8 = new TextEncoder().encode(text)
    const bytes = new Uint8Array(utf8.length + 3)
    bytes.set([0xef, 0xbb, 0xbf])
    bytes.set(utf8, 3)
    expect(decodeCsvBytes(bytes.buffer)).toBe(text)
  })

  it('回退 GB18030 解码 GBK 字节', () => {
    const gbk = new Uint8Array([
      0xd0, 0xd5, 0xc3, 0xfb, 0x2c, 0xc4, 0xea, 0xc1, 0xe4, 0x0a,
      0xd5, 0xc5, 0xc8, 0xfd, 0x2c, 0x32, 0x30,
    ])
    expect(decodeCsvBytes(gbk.buffer)).toBe('姓名,年龄\n张三,20')
  })
})

describe('detectCsvDelimiter', () => {
  it('识别制表符与分号', () => {
    expect(detectCsvDelimiter('a\tb\tc\n1\t2\t3')).toBe('\t')
    expect(detectCsvDelimiter('a;b;c\n1;2;3')).toBe(';')
    expect(detectCsvDelimiter('a,b\n1,2')).toBe(',')
  })
})

describe('matrixFromCsvText', () => {
  it('支持引号内逗号、换行与双引号转义，空单元格转 null', () => {
    const rows = matrixFromCsvText('姓名,备注,空列\n张三,"第一行,含逗号",\n李四,"两行\n内容 ""引用""",')
    expect(rows).toHaveLength(3)
    expect(rows[0]).toEqual(['姓名', '备注', '空列'])
    expect(rows[1][1]).toBe('第一行,含逗号')
    expect(rows[1][2]).toBeNull()
    expect(rows[2][1]).toBe('两行\n内容 "引用"')
  })
})

describe('parseWorkbookFile', () => {
  it('拒绝空文件、不支持的扩展名与超限文件', async () => {
    await expect(parseWorkbookFile(new File([], 'empty.csv'))).rejects.toThrow('文件为空')
    await expect(parseWorkbookFile(new File(['a'], 'a.txt'))).rejects.toThrow('仅支持')
    const big = new File(['a'], 'big.csv')
    Object.defineProperty(big, 'size', { value: MAX_FILE_BYTES + 1 })
    await expect(parseWorkbookFile(big)).rejects.toThrow('20MB')
  })

  it('解析 UTF-8 CSV 为单 Sheet', async () => {
    const file = new File(['工号,姓名\n00123,张三\n'], 'employee.csv', { type: 'text/csv' })
    const parsed = await parseWorkbookFile(file)
    expect(parsed.sheets).toHaveLength(1)
    expect(parsed.sheets[0].name).toBe('employee')
    expect(parsed.sheets[0].rows[1]).toEqual(['00123', '张三'])
  })

  it('解析 XLSX：保留多 Sheet、前导零字符串与日期文本', async () => {
    const workbook = XLSX.utils.book_new()
    const sheet = XLSX.utils.aoa_to_sheet([
      ['姓名', '入职日期', '编码'],
      ['张三', new Date(2024, 0, 2), '00123'],
    ], { cellDates: true })
    XLSX.utils.book_append_sheet(workbook, sheet, '员工')
    const second = XLSX.utils.aoa_to_sheet([['a'], ['1']])
    XLSX.utils.book_append_sheet(workbook, second, '第二页')
    const buffer = XLSX.write(workbook, { type: 'array', bookType: 'xlsx' }) as ArrayBuffer
    const parsed = await parseWorkbookFile(new File([buffer], 'sample.xlsx'))
    expect(parsed.sheets.map((item) => item.name)).toEqual(['员工', '第二页'])
    expect(parsed.sheets[0].rows[1]).toEqual(['张三', '2024-01-02', '00123'])
  })
})

