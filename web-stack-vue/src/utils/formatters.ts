import { format as formatSql } from 'sql-formatter'

export type FormatMode = 'pretty' | 'compact'
export type SqlDialect =
  | 'mysql'
  | 'mariadb'
  | 'postgresql'
  | 'sqlite'
  | 'transactsql'
  | 'plsql'
  | 'bigquery'
  | 'snowflake'
  | 'hive'
  | 'clickhouse'
export type CssLanguage = 'css' | 'scss' | 'less'
export type CsvDelimiter = ',' | '\t' | ';'

export interface FormatOptions {
  mode: FormatMode
  indent: 2 | 4
  sortKeys: boolean
  sqlDialect: SqlDialect
  cssLanguage: CssLanguage
  csvDelimiter: CsvDelimiter
}

export const DEFAULT_FORMAT_OPTIONS: FormatOptions = {
  mode: 'pretty',
  indent: 2,
  sortKeys: false,
  sqlDialect: 'mysql',
  cssLanguage: 'css',
  csvDelimiter: ',',
}

function resolveOptions(options?: Partial<FormatOptions>): FormatOptions {
  return { ...DEFAULT_FORMAT_OPTIONS, ...options }
}

const VOID_ELEMENTS = new Set([
  'area', 'base', 'br', 'col', 'embed', 'hr', 'img', 'input',
  'link', 'meta', 'param', 'source', 'track', 'wbr',
])

const RAW_TEXT_ELEMENTS = new Set(['script', 'style', 'textarea', 'title'])
const PRESERVE_WHITESPACE_ELEMENTS = new Set(['pre', 'code'])
const INLINE_ELEMENTS = new Set([
  'a', 'abbr', 'b', 'bdi', 'bdo', 'cite', 'code', 'data', 'dfn',
  'em', 'i', 'kbd', 'mark', 'q', 's', 'samp', 'small', 'span',
  'strong', 'sub', 'sup', 'time', 'u', 'var',
])

const BOOLEAN_ATTRIBUTES = new Set([
  'disabled', 'checked', 'selected', 'readonly', 'required',
  'multiple', 'autofocus', 'novalidate', 'formnovalidate',
])

const HTML_NAMESPACE = 'http://www.w3.org/1999/xhtml'

export function formatJsonText(input: string, options?: Partial<FormatOptions>): string {
  const resolved = resolveOptions(options)
  let parsed: unknown
  try {
    parsed = JSON.parse(input)
  } catch (error) {
    throw describeJsonError(input, error)
  }

  const value = resolved.sortKeys ? sortJsonKeys(parsed) : parsed
  if (resolved.mode === 'compact') {
    return JSON.stringify(value)
  }
  return JSON.stringify(value, null, resolved.indent)
}

function describeJsonError(input: string, error: unknown): Error {
  const message = error instanceof Error ? error.message : ''
  const lineColumnMatch = /at line (\d+) column (\d+)/.exec(message)
  if (lineColumnMatch) {
    return new Error(`JSON 解析失败：第 ${lineColumnMatch[1]} 行第 ${lineColumnMatch[2]} 列附近存在语法错误`)
  }
  const positionMatch = /at position (\d+)/.exec(message)
  if (!positionMatch) {
    return new Error('JSON 解析失败，请检查输入格式')
  }

  const position = Number(positionMatch[1])
  const before = input.slice(0, position)
  const line = before.split('\n').length
  const column = position - before.lastIndexOf('\n')
  return new Error(`JSON 解析失败：第 ${line} 行第 ${column} 列附近存在语法错误`)
}

function sortJsonKeys(value: unknown): unknown {
  if (Array.isArray(value)) {
    return value.map(sortJsonKeys)
  }
  if (value !== null && typeof value === 'object') {
    const source = value as Record<string, unknown>
    const sorted: Record<string, unknown> = {}
    Object.keys(source).sort().forEach((key) => {
      sorted[key] = sortJsonKeys(source[key])
    })
    return sorted
  }
  return value
}

export function formatXmlText(input: string, options?: Partial<FormatOptions>): string {
  const resolved = resolveOptions(options)
  const parser = new DOMParser()
  const documentNode = parser.parseFromString(input, 'application/xml')
  const errorNode = documentNode.getElementsByTagName('parsererror')[0]
    ?? documentNode.querySelector('parsererror')
  if (errorNode) {
    throw new Error(`XML 格式化失败：${errorNode.textContent?.trim() || '请检查输入格式'}`)
  }
  if (!documentNode.documentElement) {
    throw new Error('XML 格式化失败：未找到根元素')
  }

  const compact = resolved.mode === 'compact'
  const indentUnit = ' '.repeat(resolved.indent)
  const declarationMatch = /^\s*(<\?xml\b[^?]*\?>)/.exec(input)

  const serialize = (node: Node, depth: number): string => {
    switch (node.nodeType) {
      case Node.ELEMENT_NODE:
        return serializeXmlElement(node as Element, depth)
      case Node.TEXT_NODE:
        return escapeXmlText(node.textContent ?? '')
      case Node.CDATA_SECTION_NODE:
        return `<![CDATA[${node.textContent ?? ''}]]>`
      case Node.COMMENT_NODE:
        return `<!--${node.textContent ?? ''}-->`
      case Node.PROCESSING_INSTRUCTION_NODE: {
        const instruction = node as ProcessingInstruction
        return instruction.data
          ? `<?${instruction.target} ${instruction.data}?>`
          : `<?${instruction.target}?>`
      }
      case Node.DOCUMENT_TYPE_NODE:
        return serializeDoctype(node as DocumentType)
      default:
        return ''
    }
  }

  const serializeXmlElement = (element: Element, depth: number): string => {
    const attributes = Array.from(element.attributes)
      .map((attribute) => ` ${attribute.name}="${escapeXmlAttribute(attribute.value)}"`)
      .join('')
    const openTag = `<${element.tagName}${attributes}`
    const children = Array.from(element.childNodes)
    if (children.length === 0) {
      return `${openTag}/>`
    }

    const hasElementChild = children.some((child) => child.nodeType === Node.ELEMENT_NODE)
    const hasSignificantText = children.some((child) =>
      (child.nodeType === Node.TEXT_NODE || child.nodeType === Node.CDATA_SECTION_NODE)
      && (child.textContent ?? '').trim() !== '')

    // 混合内容与纯文本内容保持单行，避免破坏文本空白语义
    if (!hasElementChild || hasSignificantText) {
      const inner = children.map((child) => serialize(child, depth + 1)).join('')
      return `${openTag}>${inner}</${element.tagName}>`
    }

    if (compact) {
      const inner = children
        .filter((child) => !(child.nodeType === Node.TEXT_NODE && (child.textContent ?? '').trim() === ''))
        .map((child) => serialize(child, depth + 1))
        .join('')
      return `${openTag}>${inner}</${element.tagName}>`
    }

    const childIndent = indentUnit.repeat(depth + 1)
    const lines = children
      .filter((child) => !(child.nodeType === Node.TEXT_NODE && (child.textContent ?? '').trim() === ''))
      .map((child) => childIndent + serialize(child, depth + 1))
    return `${openTag}>\n${lines.join('\n')}\n${indentUnit.repeat(depth)}</${element.tagName}>`
  }

  const rootNodes = Array.from(documentNode.childNodes).filter((node) =>
    node.nodeType !== Node.TEXT_NODE || (node.textContent ?? '').trim() !== '')
  const body = rootNodes.map((node) => serialize(node, 0)).join(compact ? '' : '\n')
  const declaration = declarationMatch ? declarationMatch[1] + (compact ? '' : '\n') : ''
  return `${declaration}${body}`.trim()
}

function serializeDoctype(doctype: DocumentType): string {
  if (doctype.publicId) {
    const system = doctype.systemId ? ` "${doctype.systemId}"` : ''
    return `<!DOCTYPE ${doctype.name} PUBLIC "${doctype.publicId}"${system}>`
  }
  if (doctype.systemId) {
    return `<!DOCTYPE ${doctype.name} SYSTEM "${doctype.systemId}">`
  }
  return `<!DOCTYPE ${doctype.name}>`
}

function escapeXmlText(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
}

function escapeXmlAttribute(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/"/g, '&quot;')
    .replace(/\r/g, '&#13;')
    .replace(/\n/g, '&#10;')
    .replace(/\t/g, '&#9;')
}

export function formatHtmlText(input: string, options?: Partial<FormatOptions>): string {
  const resolved = resolveOptions(options)
  const parser = new DOMParser()
  const documentNode = parser.parseFromString(input, 'text/html')
  const indentUnit = ' '.repeat(resolved.indent)
  const isFullDocument = /<!doctype\s|<html[\s>]/i.test(input)
  const rootNodes = isFullDocument
    ? Array.from(documentNode.childNodes)
    : documentNode.body.childNodes.length > 0
      ? Array.from(documentNode.body.childNodes)
      : documentNode.head.childNodes.length > 0
        ? Array.from(documentNode.head.childNodes)
        : Array.from(documentNode.documentElement.childNodes)

  const getTagName = (element: Element): string =>
    element.namespaceURI === HTML_NAMESPACE ? element.tagName.toLowerCase() : element.tagName

  const getChildren = (element: Element): Node[] => {
    if (getTagName(element).toLowerCase() === 'template' && 'content' in element) {
      return Array.from((element as HTMLTemplateElement).content.childNodes)
    }
    return Array.from(element.childNodes)
  }

  const isRawElement = (element: Element, tag: string): boolean =>
    element.namespaceURI === HTML_NAMESPACE
    && (RAW_TEXT_ELEMENTS.has(tag) || PRESERVE_WHITESPACE_ELEMENTS.has(tag))

  const isVoidElement = (element: Element, tag: string): boolean =>
    element.namespaceURI === HTML_NAMESPACE && VOID_ELEMENTS.has(tag)

  if (resolved.mode === 'compact') {
    const serializeCompact = (node: Node): string => {
      if (node.nodeType === Node.TEXT_NODE) {
        return (node.textContent ?? '').replace(/\s+/g, ' ')
      }
      if (node.nodeType === Node.COMMENT_NODE) {
        return ''
      }
      if (node.nodeType === Node.DOCUMENT_TYPE_NODE) {
        return `<!DOCTYPE ${(node as DocumentType).name}>`
      }
      if (node.nodeType !== Node.ELEMENT_NODE) {
        return ''
      }

      const element = node as Element
      const tag = getTagName(element)
      const attributes = formatAttributes(element)
      const attributeText = attributes ? ` ${attributes}` : ''

      if (isRawElement(element, tag)) {
        return `<${tag}${attributeText}>${element.innerHTML}</${tag}>`
      }
      if (isVoidElement(element, tag)) {
        return `<${tag}${attributeText}>`
      }

      const children = getChildren(element)
      const isIgnorable = (child: Node): boolean =>
        child.nodeType === Node.COMMENT_NODE
        || (child.nodeType === Node.TEXT_NODE && (child.textContent ?? '').trim() === '')
      const meaningful = children
        .map((child, index) => (isIgnorable(child) ? -1 : index))
        .filter((index) => index >= 0)
      const firstMeaningful = meaningful.length > 0 ? meaningful[0] : -1
      const lastMeaningful = meaningful.length > 0 ? meaningful[meaningful.length - 1] : -1
      const inner = children.map((child, index) => {
        if (child.nodeType === Node.TEXT_NODE) {
          const text = (child.textContent ?? '').replace(/\s+/g, ' ')
          if (text.trim() === '' && (index < firstMeaningful || index > lastMeaningful)) {
            return ''
          }
          return text
        }
        return serializeCompact(child)
      }).join('')
      return `<${tag}${attributeText}>${inner}</${tag}>`
    }

    return rootNodes.map((node) => serializeCompact(node)).join('').trim()
  }

  const lines: string[] = []
  const walk = (node: Node, depth: number): void => {
    if (node.nodeType === Node.TEXT_NODE) {
      const text = (node.textContent ?? '').trim()
      if (text) {
        lines.push(indentUnit.repeat(depth) + text)
      }
      return
    }

    if (node.nodeType === Node.COMMENT_NODE) {
      lines.push(indentUnit.repeat(depth) + `<!--${node.textContent ?? ''}-->`)
      return
    }

    if (node.nodeType === Node.DOCUMENT_TYPE_NODE) {
      lines.push(`<!DOCTYPE ${(node as DocumentType).name}>`)
      return
    }

    if (node.nodeType !== Node.ELEMENT_NODE) {
      return
    }

    const element = node as Element
    const tag = getTagName(element)
    const attributes = formatAttributes(element)
    const attributeText = attributes ? ` ${attributes}` : ''
    const openTag = `<${tag}${attributeText}>`

    if (isRawElement(element, tag)) {
      lines.push(indentUnit.repeat(depth) + openTag + element.innerHTML + `</${tag}>`)
      return
    }

    if (isVoidElement(element, tag)) {
      lines.push(indentUnit.repeat(depth) + `<${tag}${attributeText} />`)
      return
    }

    const children = getChildren(element)
    if (children.length === 0) {
      lines.push(indentUnit.repeat(depth) + openTag + `</${tag}>`)
      return
    }

    const singleText = children.length === 1 && children[0].nodeType === Node.TEXT_NODE
      ? children[0].textContent ?? ''
      : null
    if (singleText !== null) {
      const text = singleText.trim()
      if (INLINE_ELEMENTS.has(tag) || (!text.includes('\n') && text.length < 60)) {
        lines.push(indentUnit.repeat(depth) + openTag + text + `</${tag}>`)
        return
      }
    }

    lines.push(indentUnit.repeat(depth) + openTag)
    children.forEach((child) => walk(child, depth + 1))
    lines.push(indentUnit.repeat(depth) + `</${tag}>`)
  }

  rootNodes.forEach((node) => walk(node, 0))
  return lines.join('\n').trim()
}

export function formatSqlText(input: string, options?: Partial<FormatOptions>): string {
  const resolved = resolveOptions(options)
  try {
    return formatSql(input, {
      language: resolved.sqlDialect,
      keywordCase: 'upper',
      tabWidth: resolved.indent,
      useTabs: false,
      linesBetweenQueries: 2,
    })
  } catch (error) {
    const message = error instanceof Error && error.message ? error.message : '请检查 SQL 语法'
    throw new Error(`SQL 格式化失败：${message}`)
  }
}

export async function formatYamlText(input: string, options?: Partial<FormatOptions>): Promise<string> {
  const resolved = resolveOptions(options)
  const { parseDocument } = await import('yaml')
  const document = parseDocument(input, { prettyErrors: true })
  if (document.errors.length > 0) {
    const message = document.errors[0].message.split('\n')[0]
    throw new Error(`YAML 格式化失败：${message}`)
  }
  return document.toString({ indent: resolved.indent, lineWidth: 0 })
}

export async function formatCssText(input: string, options?: Partial<FormatOptions>): Promise<string> {
  const resolved = resolveOptions(options)
  if (resolved.mode === 'compact') {
    if (resolved.cssLanguage !== 'css') {
      throw new Error('SCSS / LESS 暂不支持压缩，请切换为 CSS 或选择美化模式')
    }
    try {
      const { minify } = await import('csso')
      return minify(input).css
    } catch (error) {
      throw new Error(`CSS 压缩失败：${firstLineMessage(error, '请检查 CSS 语法')}`)
    }
  }

  const [prettier, postcssPlugin] = await Promise.all([
    import('prettier/standalone'),
    import('prettier/plugins/postcss'),
  ])
  try {
    return await prettier.format(input, {
      parser: resolved.cssLanguage,
      plugins: [postcssPlugin],
      tabWidth: resolved.indent,
      useTabs: false,
    })
  } catch (error) {
    throw new Error(`CSS 格式化失败：${firstLineMessage(error, '请检查 CSS 语法')}`)
  }
}

export async function formatMarkdownText(input: string, options?: Partial<FormatOptions>): Promise<string> {
  const resolved = resolveOptions(options)
  const [prettier, markdownPlugin] = await Promise.all([
    import('prettier/standalone'),
    import('prettier/plugins/markdown'),
  ])
  try {
    return await prettier.format(input, {
      parser: 'markdown',
      plugins: [markdownPlugin],
      tabWidth: resolved.indent,
      useTabs: false,
      proseWrap: 'preserve',
      embeddedLanguageFormatting: 'off',
    })
  } catch (error) {
    throw new Error(`Markdown 格式化失败：${firstLineMessage(error, '请检查 Markdown 语法')}`)
  }
}

export function formatCsvText(input: string, options?: Partial<FormatOptions>): string {
  const resolved = resolveOptions(options)
  const delimiter = resolved.csvDelimiter
  const rows = parseCsv(input.replace(/^\uFEFF/, ''), delimiter)
  if (rows.length === 0) {
    return ''
  }

  const columnCount = rows.reduce((max, row) => Math.max(max, row.length), 0)
  const normalized = rows.map((row) => {
    const cells = row.slice()
    while (cells.length < columnCount) {
      cells.push('')
    }
    return cells
  })
  const quoted = normalized.map((row) => row.map((cell) => needsCsvQuotes(cell, delimiter)))
  const encoded = normalized.map((row) => row.map((cell) => encodeCsvCell(cell, delimiter)))

  if (resolved.mode === 'compact') {
    return encoded.map((row) => row.join(delimiter)).join('\n')
  }

  const widths: number[] = []
  for (let column = 0; column < columnCount - 1; column += 1) {
    let width = 0
    for (let rowIndex = 0; rowIndex < encoded.length; rowIndex += 1) {
      if (!quoted[rowIndex][column]) {
        width = Math.max(width, encoded[rowIndex][column].length)
      }
    }
    widths[column] = width
  }

  return encoded
    .map((row, rowIndex) => row
      .map((cell, column) => {
        if (column === row.length - 1 || quoted[rowIndex][column]) {
          return cell
        }
        return cell + ' '.repeat(Math.max(0, widths[column] - cell.length))
      })
      .join(`${delimiter} `))
    .map((line) => line.replace(/[ \t]+$/, ''))
    .join('\n')
}

function parseCsv(input: string, delimiter: string): string[][] {
  const source = input.replace(/\r\n?/g, '\n')
  const rows: string[][] = []
  let row: string[] = []
  let field = ''
  let inQuotes = false
  let index = 0

  while (index < source.length) {
    const char = source[index]
    if (inQuotes) {
      if (char === '"') {
        if (source[index + 1] === '"') {
          field += '"'
          index += 2
          continue
        }
        inQuotes = false
        index += 1
        continue
      }
      field += char
      index += 1
      continue
    }

    if (char === '"' && field === '') {
      inQuotes = true
      index += 1
      continue
    }
    if (char === delimiter) {
      row.push(field)
      field = ''
      index += 1
      continue
    }
    if (char === '\n') {
      row.push(field)
      rows.push(row)
      row = []
      field = ''
      index += 1
      continue
    }
    field += char
    index += 1
  }

  if (inQuotes) {
    throw new Error('CSV 解析失败：存在未闭合的引号')
  }
  if (field !== '' || row.length > 0) {
    row.push(field)
    rows.push(row)
  }
  return rows
}

function needsCsvQuotes(value: string, delimiter: string): boolean {
  return value.includes(delimiter)
    || value.includes('"')
    || value.includes('\n')
    || value.includes('\r')
    || /^\s|\s$/.test(value)
}

function encodeCsvCell(value: string, delimiter: string): string {
  return needsCsvQuotes(value, delimiter)
    ? `"${value.replace(/"/g, '""')}"`
    : value
}

function firstLineMessage(error: unknown, fallback: string): string {
  if (error instanceof Error && error.message) {
    return error.message.split('\n')[0]
  }
  return fallback
}

function formatAttributes(element: Element): string {
  return Array.from(element.attributes)
    .map((attribute) => {
      if (!attribute.value && BOOLEAN_ATTRIBUTES.has(attribute.name.toLowerCase())) {
        return attribute.name
      }
      return `${attribute.name}="${escapeAttribute(attribute.value)}"`
    })
    .join(' ')
}

function escapeAttribute(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/"/g, '&quot;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
}
