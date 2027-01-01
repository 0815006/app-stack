/**
 * Excel/CSV 转 SQL 纯函数引擎：表格抽取、类型推断、转义与批量 INSERT 生成。
 * 不依赖 SheetJS，便于单元测试与复用。
 */

export type SqlDialect = 'mysql' | 'postgresql' | 'gaussdb-oracle'
export type ColumnSqlType = 'BIGINT' | 'DECIMAL' | 'DATE' | 'DATETIME' | 'VARCHAR' | 'TEXT'
export type SourceCell = string | null

export interface SourceSheet {
  name: string
  rows: SourceCell[][]
}

export interface ExtractedTable {
  header: string[]
  rows: SourceCell[][]
  rowCount: number
  skippedBlankRows: number
}

export interface ColumnMapping {
  sourceIndex: number
  sourceHeader: string
  targetName: string
  type: ColumnSqlType
  maxLength: number
  precision?: number
  scale?: number
  include: boolean
}

export interface SqlGenerateOptions {
  dialect: SqlDialect
  tableName: string
  nullForEmpty: boolean
  batchSize: number
  columns: ColumnMapping[]
  includeCreateTable?: boolean
  tableComment?: string
}

const INTEGER_RE = /^-?\d+$/
const DECIMAL_RE = /^-?\d+\.\d+$/
const DATE_RE = /^(\d{4})-(\d{2})-(\d{2})$/
const DATETIME_RE = /^(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})(?::(\d{2}))?$/

function isBlankCell(cell: SourceCell | undefined): boolean {
  return cell === null || cell === undefined || cell.trim() === ''
}

function rowIsBlank(row: SourceCell[] | undefined): boolean {
  return !row || row.every((cell) => isBlankCell(cell))
}

function isValidDateParts(year: number, month: number, day: number): boolean {
  if (month < 1 || month > 12 || day < 1 || day > 31) return false
  const date = new Date(Date.UTC(year, month - 1, day))
  return date.getUTCFullYear() === year && date.getUTCMonth() === month - 1 && date.getUTCDate() === day
}

function isValidDate(value: string): boolean {
  const matched = DATE_RE.exec(value)
  if (!matched) return false
  return isValidDateParts(Number(matched[1]), Number(matched[2]), Number(matched[3]))
}

function isValidDateTime(value: string): boolean {
  const matched = DATETIME_RE.exec(value)
  if (!matched) return false
  const hour = Number(matched[4])
  const minute = Number(matched[5])
  const second = matched[6] ? Number(matched[6]) : 0
  if (hour > 23 || minute > 59 || second > 59) return false
  return isValidDateParts(Number(matched[1]), Number(matched[2]), Number(matched[3]))
}

/** 推荐表头行：优先非空单元格多、标题不重复、下一行数据更完整的一行 */
export function detectHeaderRow(sheet: SourceSheet): number {
  const candidates: number[] = []
  const limit = Math.min(sheet.rows.length, 20)
  for (let index = 0; index < limit; index += 1) {
    if (!rowIsBlank(sheet.rows[index])) candidates.push(index)
  }
  if (!candidates.length) return -1

  let bestIndex = candidates[0]
  let bestScore = Number.NEGATIVE_INFINITY
  candidates.forEach((rowIndex, position) => {
    const row = sheet.rows[rowIndex] ?? []
    const values = row.filter((cell) => !isBlankCell(cell)).map((cell) => String(cell).trim())
    const uniqueCount = new Set(values).size
    const nextIndex = candidates[position + 1]
    const nextCount = nextIndex === undefined
      ? 0
      : (sheet.rows[nextIndex] ?? []).filter((cell) => !isBlankCell(cell)).length
    let score = values.length * 2 + uniqueCount
    // 表头通常是文本列名；整行都是数字/日期时更像数据行
    const looksLikeData = values.length > 0 && values.every((value) => (
      /^-?\d+(?:\.\d+)?$/.test(value) || isValidDate(value) || isValidDateTime(value)
    ))
    if (looksLikeData) score -= values.length * 2
    if (nextCount > values.length) score -= 3
    if (values.length === 1 && nextCount > 1) score -= 4
    if (score > bestScore) {
      bestScore = score
      bestIndex = rowIndex
    }
  })
  const bestValues = (sheet.rows[bestIndex] ?? [])
    .filter((cell) => !isBlankCell(cell))
    .map((cell) => String(cell).trim())
  if (bestValues.length && bestValues.every((value) => (
    /^-?\d+(?:\.\d+)?$/.test(value) || isValidDate(value) || isValidDateTime(value)
  ))) {
    return -1
  }
  return bestIndex
}

/** 规范化列名：空白转下划线，非法字符转下划线，数字开头补 col_，空标题用 column_N */
export function normalizeColumnName(header: string, fallbackIndex: number): string {
  const trimmed = (header ?? '').trim()
  if (!trimmed) return `column_${fallbackIndex + 1}`
  let name = trimmed
    .replace(/\s+/g, '_')
    .replace(/[^\p{L}\p{N}_]/gu, '_')
    .replace(/_+/g, '_')
    .replace(/^_+|_+$/g, '')
  if (!name) return `column_${fallbackIndex + 1}`
  if (/^\d/.test(name)) name = `col_${name}`
  return name
}

export function extractTableData(sheet: SourceSheet, headerRowIndex: number): ExtractedTable {
  const hasHeader = headerRowIndex >= 0 && headerRowIndex < sheet.rows.length
  const dataStart = hasHeader ? headerRowIndex + 1 : 0
  let width = hasHeader ? (sheet.rows[headerRowIndex] ?? []).length : 0
  for (let index = dataStart; index < sheet.rows.length; index += 1) {
    width = Math.max(width, (sheet.rows[index] ?? []).length)
  }
  if (!width) width = 0

  const header: string[] = []
  for (let column = 0; column < width; column += 1) {
    const raw = hasHeader ? (sheet.rows[headerRowIndex] ?? [])[column] : null
    header.push(normalizeColumnName(raw ?? '', column))
  }

  const rows: SourceCell[][] = []
  let skippedBlankRows = 0
  for (let index = dataStart; index < sheet.rows.length; index += 1) {
    const source = sheet.rows[index] ?? []
    if (rowIsBlank(source)) {
      skippedBlankRows += 1
      continue
    }
    const row: SourceCell[] = []
    for (let column = 0; column < width; column += 1) {
      const cell = source[column]
      row.push(cell === undefined || cell === null ? null : cell)
    }
    rows.push(row)
  }

  return { header, rows, rowCount: rows.length, skippedBlankRows }
}

type ValueKind = 'integer' | 'decimal' | 'date' | 'datetime' | 'text'

function classifyValue(value: string): ValueKind {
  const trimmed = value.trim()
  if (INTEGER_RE.test(trimmed)) {
    if (/^-?0\d/.test(trimmed)) return 'text'
    return 'integer'
  }
  if (DECIMAL_RE.test(trimmed)) return 'decimal'
  if (isValidDate(trimmed)) return 'date'
  if (isValidDateTime(trimmed)) return 'datetime'
  return 'text'
}

export function inferColumnType(values: SourceCell[]): Pick<ColumnMapping, 'type' | 'maxLength' | 'precision' | 'scale'> {
  const samples = values
    .filter((cell): cell is string => cell !== null && cell !== undefined && cell.trim() !== '')
    .map((cell) => cell.trim())
  if (!samples.length) return { type: 'VARCHAR', maxLength: 255 }

  const kinds = new Set<ValueKind>(samples.map(classifyValue))

  if (kinds.size === 1 && kinds.has('integer')) {
    const allSafe = samples.every((value) => Number.isSafeInteger(Number(value)))
    return allSafe ? { type: 'BIGINT', maxLength: 0 } : { type: 'TEXT', maxLength: 0 }
  }

  if (kinds.size === 1 && kinds.has('date')) return { type: 'DATE', maxLength: 0 }
  if (kinds.size === 1 && kinds.has('datetime')) return { type: 'DATETIME', maxLength: 0 }

  const numericKinds = [...kinds].every((kind) => kind === 'integer' || kind === 'decimal')
  if (numericKinds && kinds.has('decimal')) {
    let maxScale = 0
    let maxIntegerDigits = 1
    let valid = true
    samples.forEach((value) => {
      const unsigned = value.replace(/^-/, '')
      const parts = unsigned.split('.')
      const integerDigits = parts[0].replace(/^0+/, '').length || 1
      const scale = parts[1]?.length ?? 0
      maxIntegerDigits = Math.max(maxIntegerDigits, integerDigits)
      maxScale = Math.max(maxScale, scale)
      if (maxIntegerDigits + maxScale > 65 || maxScale > 30) valid = false
    })
    if (valid) {
      return { type: 'DECIMAL', maxLength: 0, precision: maxIntegerDigits + maxScale, scale: maxScale }
    }
    return { type: 'TEXT', maxLength: 0 }
  }

  if (kinds.size > 1) return { type: 'TEXT', maxLength: 0 }

  const maxLength = samples.reduce((max, value) => Math.max(max, value.length), 0)
  if (maxLength > 1024) return { type: 'TEXT', maxLength: 0 }
  return { type: 'VARCHAR', maxLength: Math.max(64, maxLength) }
}

export function buildColumnMappings(header: string[], rows: SourceCell[][]): ColumnMapping[] {
  const used = new Set<string>()
  return header.map((rawHeader, columnIndex) => {
    const baseName = normalizeColumnName(rawHeader, columnIndex)
    let targetName = baseName
    let suffix = 2
    while (used.has(targetName.toLowerCase())) {
      targetName = `${baseName}_${suffix}`
      suffix += 1
    }
    used.add(targetName.toLowerCase())
    const values = rows.map((row) => row[columnIndex] ?? null)
    const inferred = inferColumnType(values)
    return {
      sourceIndex: columnIndex,
      sourceHeader: (rawHeader ?? '').trim(),
      targetName,
      type: inferred.type,
      maxLength: inferred.maxLength,
      precision: inferred.precision,
      scale: inferred.scale,
      include: true,
    }
  })
}

/** 规范化表名：空白转下划线、非法字符转下划线、数字开头补 t_ */
export function normalizeTableName(raw: string): string {
  let name = (raw ?? '')
    .trim()
    .replace(/\s+/g, '_')
    .replace(/[^\p{L}\p{N}_]/gu, '_')
    .replace(/_+/g, '_')
    .replace(/^_+|_+$/g, '')
  if (!name) return ''
  if (/^\d/.test(name)) name = `t_${name}`
  return name
}

export function escapeSqlIdentifier(name: string, dialect: SqlDialect): string {
  if (dialect === 'mysql') return `\`${name.replace(/`/g, '``')}\``
  // PostgreSQL 与 GaussDB（Oracle 兼容）均使用标准双引号标识符
  return `"${name.replace(/"/g, '""')}"`
}

export function escapeSqlString(value: string, dialect: SqlDialect): string {
  let text = value.replace(/'/g, "''")
  // MySQL 默认 sql_mode 下反斜杠是转义符，必须双写；PostgreSQL/GaussDB 按字面保留
  if (dialect === 'mysql') text = text.replace(/\\/g, '\\\\')
  return `'${text}'`
}

function formatCell(
  value: SourceCell | undefined,
  column: ColumnMapping,
  dialect: SqlDialect,
  nullForEmpty: boolean,
): string {
  if (value === null || value === undefined || value.trim() === '') {
    // Oracle 兼容模式下 '' 等价于 NULL，空值只能输出 NULL
    if (nullForEmpty || dialect === 'gaussdb-oracle') return 'NULL'
    return "''"
  }
  if (dialect === 'gaussdb-oracle' && column.type === 'DATE') {
    return `DATE '${value.replace(/'/g, "''")}'`
  }
  if (dialect === 'gaussdb-oracle' && column.type === 'DATETIME') {
    return `TIMESTAMP '${value.replace(/'/g, "''")}'`
  }
  return escapeSqlString(value, dialect)
}

function columnTypeSql(column: ColumnMapping, dialect: SqlDialect): string {
  const name = column.targetName.trim()
  if (column.type === 'BIGINT' || column.type === 'DATE') return column.type
  if (column.type === 'DATETIME') return dialect === 'mysql' ? 'DATETIME' : 'TIMESTAMP'
  if (column.type === 'TEXT') return dialect === 'gaussdb-oracle' ? 'CLOB' : 'TEXT'
  if (column.type === 'VARCHAR') {
    const length = column.maxLength || 255
    if (!Number.isInteger(length) || length < 1 || length > 65535) {
      throw new Error(`字段「${name}」的 VARCHAR 长度必须为 1–65535 的整数`)
    }
    return dialect === 'gaussdb-oracle' ? `VARCHAR2(${length})` : `VARCHAR(${length})`
  }
  const precision = column.precision ?? 18
  const scale = column.scale ?? 2
  if (!Number.isInteger(precision) || precision < 1 || precision > 65) {
    throw new Error(`字段「${name}」的 DECIMAL 精度必须为 1–65 的整数`)
  }
  if (!Number.isInteger(scale) || scale < 0 || scale > 30 || scale > precision) {
    throw new Error(`字段「${name}」的小数位必须为 0–30 且不能大于精度`)
  }
  return dialect === 'gaussdb-oracle' ? `NUMBER(${precision},${scale})` : `DECIMAL(${precision},${scale})`
}

/** 生成可选的 CREATE TABLE 与表/字段注释语句；不生成 DROP、TRUNCATE 等破坏性语句 */
export function buildCreateTableStatements(options: SqlGenerateOptions): string[] {
  const tableName = normalizeTableName(options.tableName)
  if (!tableName) throw new Error('表名不能为空')
  const columns = options.columns.filter((column) => column.include && column.targetName.trim() !== '')
  if (!columns.length) throw new Error('至少需要一个导出字段')

  const tableIdent = escapeSqlIdentifier(tableName, options.dialect)
  const tableComment = (options.tableComment ?? '').trim()
  const statements: string[] = []

  if (options.dialect === 'mysql') {
    const definitions = columns.map((column) => {
      const comment = column.sourceHeader.trim()
      const commentSql = comment ? ` COMMENT ${escapeSqlString(comment, 'mysql')}` : ''
      return `  ${escapeSqlIdentifier(column.targetName.trim(), 'mysql')} ${columnTypeSql(column, 'mysql')}${commentSql}`
    })
    const tableCommentSql = tableComment ? ` COMMENT=${escapeSqlString(tableComment, 'mysql')}` : ''
    statements.push(
      `CREATE TABLE ${tableIdent} (\n${definitions.join(',\n')}\n) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4${tableCommentSql};`,
    )
    return statements
  }

  const definitions = columns.map((column) => (
    `  ${escapeSqlIdentifier(column.targetName.trim(), options.dialect)} ${columnTypeSql(column, options.dialect)}`
  ))
  statements.push(`CREATE TABLE ${tableIdent} (\n${definitions.join(',\n')}\n);`)
  if (tableComment) {
    statements.push(`COMMENT ON TABLE ${tableIdent} IS ${escapeSqlString(tableComment, options.dialect)};`)
  }
  columns.forEach((column) => {
    const comment = column.sourceHeader.trim()
    if (!comment) return
    const columnIdent = escapeSqlIdentifier(column.targetName.trim(), options.dialect)
    statements.push(`COMMENT ON COLUMN ${tableIdent}.${columnIdent} IS ${escapeSqlString(comment, options.dialect)};`)
  })
  return statements
}

export function generateInsertStatements(options: SqlGenerateOptions, rows: SourceCell[][]): string[] {
  const tableName = normalizeTableName(options.tableName)
  if (!tableName) throw new Error('表名不能为空')
  const columns = options.columns.filter((column) => column.include && column.targetName.trim() !== '')
  if (!columns.length) throw new Error('至少需要一个导出字段')
  if (!rows.length) return []

  const batchSize = Math.max(1, Math.min(1000, Math.floor(options.batchSize || 200)))
  const columnSql = columns.map((column) => escapeSqlIdentifier(column.targetName.trim(), options.dialect)).join(', ')
  const statements: string[] = []

  for (let start = 0; start < rows.length; start += batchSize) {
    const batch = rows.slice(start, start + batchSize)
    const values = batch.map((row) => {
      const cells = columns.map((column) => formatCell(row[column.sourceIndex], column, options.dialect, options.nullForEmpty))
      return `(${cells.join(', ')})`
    })
    statements.push(
      `INSERT INTO ${escapeSqlIdentifier(tableName, options.dialect)} (${columnSql}) VALUES\n${values.join(',\n')};`,
    )
  }
  return statements
}

export function buildSqlFile(statements: string[]): string {
  if (!statements.length) return ''
  return `\uFEFF${statements.join('\n\n')}\n`
}

export function buildSqlPreview(options: SqlGenerateOptions, rows: SourceCell[][], maxRows: number): string {
  if (!rows.length) return ''
  const previewRows = rows.slice(0, Math.max(1, maxRows))
  const statements = [
    ...(options.includeCreateTable ? buildCreateTableStatements(options) : []),
    ...generateInsertStatements(options, previewRows),
  ]
  if (!statements.length) return ''
  const comment = previewRows.length < rows.length
    ? `-- 预览前 ${previewRows.length} 行，共 ${rows.length} 行；完整内容以导出文件为准\n`
    : ''
  return `${comment}${statements.join('\n\n')}`
}

