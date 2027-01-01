export type ConfigConversionDirection = 'xml-to-json' | 'json-to-xml'

export interface ConfigConversionOptions {
  direction: ConfigConversionDirection
  indent?: 2 | 4
  inferTypes?: boolean
  rootName?: string
}

const MAX_INPUT_LENGTH = 5 * 1024 * 1024
const XML_NAME_PATTERN = /^(?:[\p{L}_][\p{L}\p{N}._-]*:)?[\p{L}_][\p{L}\p{N}._-]*$/u
const INTEGER_PATTERN = /^-?(?:0|[1-9]\d*)$/
const DECIMAL_PATTERN = /^-?(?:0|[1-9]\d*)(?:\.\d+)(?:[eE][+-]?\d+)?$|^-?(?:0|[1-9]\d*)[eE][+-]?\d+$/

export function convertConfigText(input: string, options: ConfigConversionOptions): string {
  if (!input.trim()) {
    throw new Error('请输入待转换内容')
  }
  if (input.length > MAX_INPUT_LENGTH) {
    throw new Error('输入内容超过 5 MB 上限，请拆分后再转换')
  }

  return options.direction === 'xml-to-json'
    ? convertXmlToJson(input, options)
    : convertJsonToXml(input, options)
}

function convertXmlToJson(input: string, options: ConfigConversionOptions): string {
  if (/<!DOCTYPE/i.test(input)) {
    throw new Error('出于安全考虑，不支持包含 DOCTYPE 的 XML')
  }

  const document = new DOMParser().parseFromString(input, 'application/xml')
  const parserError = document.getElementsByTagName('parsererror')[0]
  if (parserError) {
    const detail = parserError.textContent?.replace(/\s+/g, ' ').trim().slice(0, 180)
    throw new Error(`XML 解析失败：${detail || '请检查输入格式'}`)
  }

  const root = document.documentElement
  if (!root) {
    throw new Error('XML 解析失败：未找到根元素')
  }

  const result = createNullPrototypeRecord()
  result[root.tagName] = elementToJsonValue(root, options.inferTypes === true)
  return JSON.stringify(result, null, options.indent ?? 2)
}

function elementToJsonValue(element: Element, inferTypes: boolean): unknown {
  const result = createNullPrototypeRecord()
  const attributes = Array.from(element.attributes)
  const children = Array.from(element.children)
  const directText = collectDirectText(element)

  for (const attribute of attributes) {
    result[`@${attribute.name}`] = attribute.value
  }

  if (children.length > 0 && directText.trim()) {
    throw new Error(`不支持混合内容：元素 <${element.tagName}> 同时包含文本和子元素`)
  }

  if (children.length === 0) {
    if (attributes.length === 0) {
      return coerceXmlText(directText, inferTypes)
    }
    if (directText !== '') {
      result['#text'] = coerceXmlText(directText, inferTypes)
    }
    return result
  }

  const groups = new Map<string, unknown[]>()
  for (const child of children) {
    const values = groups.get(child.tagName) ?? []
    values.push(elementToJsonValue(child, inferTypes))
    groups.set(child.tagName, values)
  }

  for (const [name, values] of groups) {
    result[name] = values.length === 1 ? values[0] : values
  }
  return result
}

function collectDirectText(element: Element): string {
  let text = ''
  for (const node of Array.from(element.childNodes)) {
    if (node.nodeType === 3 || node.nodeType === 4) {
      text += node.nodeValue ?? ''
    }
  }
  return text
}

function coerceXmlText(text: string, inferTypes: boolean): string | number | boolean {
  if (!inferTypes) {
    return text
  }

  const trimmed = text.trim()
  if (!trimmed) {
    return text
  }
  if (/^(?:true|false)$/i.test(trimmed)) {
    return trimmed.toLowerCase() === 'true'
  }
  if (INTEGER_PATTERN.test(trimmed)) {
    const numeric = Number(trimmed)
    return Number.isSafeInteger(numeric) ? numeric : text
  }
  if (DECIMAL_PATTERN.test(trimmed)) {
    const numeric = Number(trimmed)
    return Number.isFinite(numeric) ? numeric : text
  }
  return text
}

function convertJsonToXml(input: string, options: ConfigConversionOptions): string {
  let parsed: unknown
  try {
    parsed = JSON.parse(input)
  } catch (error) {
    const detail = error instanceof Error ? error.message : '请检查输入格式'
    throw new Error(`JSON 解析失败：${detail}`)
  }

  if (!isRecord(parsed)) {
    throw new Error('JSON 顶层必须是对象')
  }

  const keys = Object.keys(parsed)
  let rootName: string
  let rootValue: unknown
  if (keys.length === 1) {
    rootName = keys[0]
    rootValue = parsed[rootName]
    if (Array.isArray(rootValue)) {
      throw new Error('XML 只能有一个根元素，顶层字段不能是数组')
    }
  } else {
    rootName = (options.rootName ?? 'root').trim()
    rootValue = parsed
  }

  assertXmlName(rootName, '根元素')
  const indent = options.indent ?? 2
  const renderer = new XmlRenderer(indent)
  return `<?xml version="1.0" encoding="UTF-8"?>\n${renderer.renderElement(rootName, rootValue, 0)}`
}

class XmlRenderer {
  private readonly indentUnit: string

  constructor(indent: number) {
    this.indentUnit = ' '.repeat(indent)
  }

  renderElement(name: string, value: unknown, depth: number): string {
    assertXmlName(name, '元素名')
    const pad = this.indentUnit.repeat(depth)

    if (value === null) {
      return `${pad}<${name}/>`
    }
    if (!isRecord(value)) {
      const text = primitiveToText(value, `元素 <${name}>`)
      return text === ''
        ? `${pad}<${name}/>`
        : `${pad}<${name}>${escapeXmlText(text)}</${name}>`
    }

    const attributes: string[] = []
    const childLines: string[] = []
    let textContent = ''

    for (const [key, childValue] of Object.entries(value)) {
      if (key.startsWith('@')) {
        const attributeName = key.slice(1)
        assertXmlName(attributeName, `元素 <${name}> 的属性名`)
        if (isRecord(childValue) || Array.isArray(childValue)) {
          throw new Error(`属性 ${key} 的值必须是字符串、数字、布尔值或 null`)
        }
        const attributeValue = childValue === null ? '' : primitiveToText(childValue, `属性 ${key}`)
        attributes.push(`${attributeName}="${escapeXmlAttribute(attributeValue)}"`)
        continue
      }

      if (key === '#text') {
        if (isRecord(childValue) || Array.isArray(childValue)) {
          throw new Error('#text 的值必须是字符串、数字、布尔值或 null')
        }
        textContent = childValue === null ? '' : primitiveToText(childValue, '#text')
        continue
      }

      assertXmlName(key, `元素 <${name}> 的子元素名`)
      if (Array.isArray(childValue)) {
        for (const item of childValue) {
          if (Array.isArray(item)) {
            throw new Error(`子元素 ${key} 不支持嵌套数组`)
          }
          childLines.push(this.renderElement(key, item, depth + 1))
        }
      } else {
        childLines.push(this.renderElement(key, childValue, depth + 1))
      }
    }

    if (childLines.length > 0 && textContent !== '') {
      throw new Error(`不支持混合内容：元素 <${name}> 同时包含 #text 和子元素`)
    }

    const attributeText = attributes.length > 0 ? ` ${attributes.join(' ')}` : ''
    if (childLines.length === 0) {
      if (textContent === '') {
        return `${pad}<${name}${attributeText}/>`
      }
      return `${pad}<${name}${attributeText}>${escapeXmlText(textContent)}</${name}>`
    }

    return `${pad}<${name}${attributeText}>\n${childLines.join('\n')}\n${pad}</${name}>`
  }
}

function primitiveToText(value: unknown, location: string): string {
  if (typeof value === 'string') {
    return value
  }
  if (typeof value === 'number' || typeof value === 'boolean') {
    return String(value)
  }
  throw new Error(`${location} 的值类型不受支持`)
}

function escapeXmlText(value: string): string {
  assertXmlCharacters(value)
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
}

function escapeXmlAttribute(value: string): string {
  assertXmlCharacters(value)
  return escapeXmlText(value)
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&apos;')
}

function assertXmlCharacters(value: string): void {
  if (/[\u0000-\u0008\u000B\u000C\u000E-\u001F\uFFFE\uFFFF]/.test(value)) {
    throw new Error('内容包含 XML 1.0 不允许的控制字符')
  }
}

function assertXmlName(name: string, location: string): void {
  if (!XML_NAME_PATTERN.test(name)) {
    throw new Error(`${location}“${name}”不是合法的 XML 名称`)
  }
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function createNullPrototypeRecord(): Record<string, unknown> {
  return Object.create(null) as Record<string, unknown>
}
