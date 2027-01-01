import type { CellObject, WorkBook, WorkSheet } from 'xlsx'
import type * as XlsxModule from 'xlsx'
import type { SourceCell, SourceSheet } from './excelToSql'

export interface ParsedWorkbook {
  fileName: string
  sheets: SourceSheet[]
  warnings: string[]
}

export const MAX_FILE_BYTES = 20 * 1024 * 1024
export const ROW_WARN_LIMIT = 50_000
export const ROW_HARD_LIMIT = 200_000

const SUPPORTED_EXTENSIONS = ['.xlsx', '.xls', '.csv']

function fileExtension(name: string): string {
  const index = name.lastIndexOf('.')
  return index >= 0 ? name.slice(index).toLowerCase() : ''
}

function fileBaseName(name: string): string {
  const index = name.lastIndexOf('.')
  return (index > 0 ? name.slice(0, index) : name).trim() || 'data'
}

/** 识别 CSV 分隔符：统计引号外的制表符、分号、逗号，取出现最多者，默认逗号 */
export function detectCsvDelimiter(text: string): ',' | ';' | '\t' {
  const counts: Record<',' | ';' | '\t', number> = { ',': 0, ';': 0, '\t': 0 }
  let inQuotes = false
  let lines = 0
  for (let index = 0; index < text.length; index += 1) {
    const char = text.charAt(index)
    if (char === '"') {
      if (inQuotes && text.charAt(index + 1) === '"') {
        index += 1
      } else {
        inQuotes = !inQuotes
      }
      continue
    }
    if (inQuotes) continue
    if (char === '\n') {
      lines += 1
      if (lines >= 20) break
      continue
    }
    if (char === ',' || char === ';' || char === '\t') counts[char] += 1
  }
  let best: ',' | ';' | '\t' = ','
  ;(['\t', ';', ','] as const).forEach((candidate) => {
    if (counts[candidate] > counts[best]) best = candidate
  })
  return best
}

/** 解码 CSV 字节：优先 UTF-8（含 BOM），失败回退 GB18030，兼容 UTF-16 BOM */
export function decodeCsvBytes(bytes: ArrayBuffer): string {
  const view = new Uint8Array(bytes)
  if (view.length >= 3 && view[0] === 0xef && view[1] === 0xbb && view[2] === 0xbf) {
    return new TextDecoder('utf-8').decode(view.subarray(3))
  }
  if (view.length >= 2 && view[0] === 0xff && view[1] === 0xfe) {
    return new TextDecoder('utf-16le').decode(view.subarray(2))
  }
  if (view.length >= 2 && view[0] === 0xfe && view[1] === 0xff) {
    return new TextDecoder('utf-16be').decode(view.subarray(2))
  }
  try {
    return new TextDecoder('utf-8', { fatal: true }).decode(view)
  } catch {
    return new TextDecoder('gb18030').decode(view)
  }
}

function csvCell(raw: string): SourceCell {
  return raw.trim() === '' ? null : raw
}

/** 将 CSV 文本解析为二维矩阵：支持引号、转义引号、引号内分隔符与换行 */
export function matrixFromCsvText(text: string): SourceCell[][] {
  const source = text.charCodeAt(0) === 0xfeff ? text.slice(1) : text
  const delimiter = detectCsvDelimiter(source)
  const rows: SourceCell[][] = []
  let row: SourceCell[] = []
  let field = ''
  let inQuotes = false

  const endField = (): void => {
    row.push(csvCell(field))
    field = ''
  }
  const endRow = (): void => {
    endField()
    rows.push(row)
    row = []
  }

  for (let index = 0; index < source.length; index += 1) {
    const char = source.charAt(index)
    if (inQuotes) {
      if (char === '"') {
        if (source.charAt(index + 1) === '"') {
          field += '"'
          index += 1
        } else {
          inQuotes = false
        }
      } else {
        field += char
      }
      continue
    }
    if (char === '"' && field === '') {
      inQuotes = true
    } else if (char === delimiter) {
      endField()
    } else if (char === '\r' || char === '\n') {
      if (char === '\r' && source.charAt(index + 1) === '\n') index += 1
      endRow()
    } else {
      field += char
    }
  }
  if (field !== '' || row.length > 0) endRow()
  return rows
}

function pad2(value: number): string {
  return value < 10 ? `0${value}` : String(value)
}

function formatDateCell(date: Date): string {
  const day = `${date.getFullYear()}-${pad2(date.getMonth() + 1)}-${pad2(date.getDate())}`
  const hasTime = date.getHours() !== 0 || date.getMinutes() !== 0 || date.getSeconds() !== 0
  if (!hasTime) return day
  return `${day} ${pad2(date.getHours())}:${pad2(date.getMinutes())}:${pad2(date.getSeconds())}`
}

function isDateFormat(format: string | number | undefined, xlsx: typeof XlsxModule): boolean {
  if (!format) return false
  const text = String(format)
  const ssf = xlsx.SSF as unknown as { is_date?: (value: string) => boolean }
  if (typeof ssf.is_date === 'function') return ssf.is_date(text)
  const cleaned = text.replace(/"[^"]*"/g, '').replace(/\[[^\]]*\]/g, '')
  return /[ymdhs]/i.test(cleaned)
}

function cellToSource(cell: CellObject | undefined, warnings: Set<string>, xlsx: typeof XlsxModule): SourceCell {
  if (!cell || cell.v === null || cell.v === undefined) return null
  if (cell.t === 'e') {
    warnings.add('存在公式错误单元格，已按空值处理')
    return null
  }
  if (cell.t === 'd') {
    if (cell.v instanceof Date) return formatDateCell(cell.v)
    return String(cell.v)
  }
  if (cell.t === 'n' && typeof cell.v === 'number') {
    // 不用 cellDates，避免 SheetJS 本地时区与 Excel 序列号换算产生 8 小时偏移
    if (isDateFormat(cell.z, xlsx)) {
      const parsed = xlsx.SSF.parse_date_code(cell.v)
      if (parsed && parsed.y > 0) {
        const day = `${parsed.y}-${pad2(parsed.m)}-${pad2(parsed.d)}`
        const hasTime = parsed.H !== 0 || parsed.M !== 0 || parsed.S !== 0
        return hasTime ? `${day} ${pad2(parsed.H)}:${pad2(parsed.M)}:${pad2(Math.floor(parsed.S))}` : day
      }
    }
    if (Number.isInteger(cell.v) && !Number.isSafeInteger(cell.v)) {
      warnings.add('检测到超出安全整数范围的数值单元格，已尽量按单元格显示文本保留，请核对原始数据')
      const display = typeof cell.w === 'string' && cell.w.trim() ? cell.w.trim() : String(cell.v)
      return display
    }
    const display = typeof cell.w === 'string' ? cell.w.trim() : ''
    if (/^0\d+$/.test(display)) return display
    return String(cell.v)
  }
  if (cell.t === 'b') return cell.v ? 'true' : 'false'
  const text = String(cell.v)
  return text.trim() === '' ? null : text
}

function worksheetToRows(worksheet: WorkSheet, warnings: Set<string>, xlsx: typeof XlsxModule): SourceCell[][] {
  if (!worksheet['!ref']) return []
  const range = xlsx.utils.decode_range(worksheet['!ref'])
  const rows: SourceCell[][] = []
  for (let r = range.s.r; r <= range.e.r; r += 1) {
    const row: SourceCell[] = []
    for (let c = range.s.c; c <= range.e.c; c += 1) {
      const address = xlsx.utils.encode_cell({ r, c })
      row.push(cellToSource(worksheet[address] as CellObject | undefined, warnings, xlsx))
    }
    rows.push(row)
  }
  return rows
}

export async function parseWorkbookFile(file: File): Promise<ParsedWorkbook> {
  if (!file || file.size === 0) throw new Error('文件为空，请重新选择')
  if (file.size > MAX_FILE_BYTES) throw new Error('文件超过 20MB 上限，请拆分后再转换')
  const extension = fileExtension(file.name)
  if (!SUPPORTED_EXTENSIONS.includes(extension)) throw new Error('仅支持 .xlsx、.xls、.csv 文件')

  const buffer = await file.arrayBuffer()
  const warnings = new Set<string>()

  if (extension === '.csv') {
    const text = decodeCsvBytes(buffer)
    if (!text.trim()) throw new Error('CSV 文件没有可解析的内容')
    const rows = matrixFromCsvText(text)
    return {
      fileName: file.name,
      sheets: [{ name: fileBaseName(file.name), rows }],
      warnings: [...warnings],
    }
  }

  const loaded = await import('xlsx')
  const fallback = loaded as unknown as { default?: typeof loaded }
  const XLSX = 'utils' in loaded ? loaded : fallback.default ?? loaded
  let workbook: WorkBook
  try {
    workbook = XLSX.read(buffer, { type: 'array', cellNF: true })
  } catch (error) {
    throw new Error(`Excel 解析失败：${error instanceof Error ? error.message : '文件可能已损坏'}`)
  }

  const sheets: SourceSheet[] = workbook.SheetNames.map((name) => {
    const worksheet = workbook.Sheets[name]
    return { name, rows: worksheet ? worksheetToRows(worksheet, warnings, XLSX) : [] }
  })
  if (!sheets.length) throw new Error('工作簿中没有可读取的 Sheet')
  return { fileName: file.name, sheets, warnings: [...warnings] }
}

