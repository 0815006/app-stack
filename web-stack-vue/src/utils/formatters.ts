import { format as formatSql } from 'sql-formatter'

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

export function formatJsonText(input: string): string {
  try {
    return JSON.stringify(JSON.parse(input), null, 2)
  } catch {
    throw new Error('JSON 解析失败，请检查输入格式')
  }
}

export function formatXmlText(input: string): string {
  const parser = new DOMParser()
  const documentNode = parser.parseFromString(input, 'application/xml')
  const errorNode = documentNode.querySelector('parsererror')
  if (errorNode) {
    throw new Error(`XML 格式化失败：${errorNode.textContent || '请检查输入格式'}`)
  }

  const indentUnit = '  '
  const normalized = input.replace(/>\s+</g, '><')
  const tokens = normalized.split(/(<[^>]+>)/g).filter((token) => token && token.trim())
  const lines: string[] = []
  let indent = 0

  tokens.forEach((token, index) => {
    if (/^<\/\w/.test(token)) {
      indent = Math.max(0, indent - 1)
      lines.push(indentUnit.repeat(indent) + token)
      return
    }

    if (/^<[?!]/.test(token) || /\/>$/.test(token)) {
      lines.push(indentUnit.repeat(indent) + token)
      return
    }

    if (/^<\w/.test(token)) {
      lines.push(indentUnit.repeat(indent) + token)
      const nextToken = tokens[index + 1] || ''
      if (nextToken && !/^<\//.test(nextToken)) {
        indent += 1
      }
      return
    }

    lines.push(indentUnit.repeat(indent) + token)
  })

  return lines.join('\n').trim()
}

export function formatHtmlText(input: string): string {
  const parser = new DOMParser()
  const documentNode = parser.parseFromString(input, 'text/html')
  const errorNode = documentNode.querySelector('parsererror')
  if (errorNode) {
    throw new Error(`HTML 格式化失败：${errorNode.textContent || '请检查输入格式'}`)
  }

  const indentUnit = '  '
  const lines: string[] = []

  const walk = (node: Node, depth: number): void => {
    if (node.nodeType === Node.TEXT_NODE) {
      const text = node.textContent || ''
      const parentTag = node.parentElement?.tagName.toLowerCase() || ''
      if (RAW_TEXT_ELEMENTS.has(parentTag) || PRESERVE_WHITESPACE_ELEMENTS.has(parentTag)) {
        if (text) {
          lines.push(text)
        }
      } else {
        const trimmed = text.trim()
        if (trimmed) {
          lines.push(indentUnit.repeat(depth) + trimmed)
        }
      }
      return
    }

    if (node.nodeType === Node.COMMENT_NODE) {
      lines.push(indentUnit.repeat(depth) + `<!--${node.textContent || ''}-->`)
      return
    }

    if (node.nodeType !== Node.ELEMENT_NODE) {
      return
    }

    const element = node as Element
    const tag = element.tagName.toLowerCase()
    const attributes = formatAttributes(element)
    const openTag = attributes ? `<${tag} ${attributes}>` : `<${tag}>`

    if (RAW_TEXT_ELEMENTS.has(tag)) {
      lines.push(indentUnit.repeat(depth) + openTag + element.innerHTML + `</${tag}>`)
      return
    }

    if (VOID_ELEMENTS.has(tag)) {
      lines.push(indentUnit.repeat(depth) + `<${tag}${attributes ? ` ${attributes}` : ''} />`)
      return
    }

    const children = Array.from(element.childNodes)
    if (children.length === 0) {
      lines.push(indentUnit.repeat(depth) + openTag + `</${tag}>`)
      return
    }

    const isTextOnly = children.length === 1 && children[0].nodeType === Node.TEXT_NODE
    if (isTextOnly) {
      const text = children[0].textContent || ''
      if (INLINE_ELEMENTS.has(tag) || (!text.includes('\n') && text.length < 60)) {
        lines.push(indentUnit.repeat(depth) + openTag + text + `</${tag}>`)
        return
      }
    }

    lines.push(indentUnit.repeat(depth) + openTag)
    children.forEach((child) => walk(child, depth + 1))
    lines.push(indentUnit.repeat(depth) + `</${tag}>`)
  }

  const root = documentNode.body.childNodes.length > 0
    ? documentNode.body
    : documentNode.documentElement
  Array.from(root.childNodes).forEach((child) => walk(child, 0))

  return lines.join('\n').trim()
}

export function formatSqlText(input: string): string {
  try {
    return formatSql(input, {
      language: 'mysql',
      keywordCase: 'upper',
      linesBetweenQueries: 2,
    })
  } catch (error) {
    const message = error instanceof Error && error.message ? error.message : '请检查 SQL 语法'
    throw new Error(`SQL 格式化失败：${message}`)
  }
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
