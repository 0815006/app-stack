/**
 * docExtract.ts - 文本提取解析引擎（自 app-aicode TextExtract.vue 抽取并类型化，纯前端实现）。
 */

let xlsxModule: typeof import('xlsx') | null = null
let mammothModule: typeof import('mammoth') | null = null
let turndownModule: typeof import('turndown') | null = null

/**
 * 兼容 CJS 模块的 default 包装（Vite 互操作）。
 */
function unwrapDefault<T extends object>(mod: T): T {
  const candidate = (mod as T & { default?: T }).default
  return candidate ?? mod
}

async function loadXlsx(): Promise<typeof import('xlsx')> {
  if (!xlsxModule) {
    xlsxModule = unwrapDefault(await import('xlsx'))
  }
  return xlsxModule
}

async function loadMammoth(): Promise<typeof import('mammoth')> {
  if (!mammothModule) {
    mammothModule = unwrapDefault(await import('mammoth'))
  }
  return mammothModule
}

async function loadTurndown(): Promise<typeof import('turndown')> {
  if (!turndownModule) {
    const mod = await import('turndown')
    // Vite 互操作下模块命名空间可能带 default 包装，运行时取 default
    const candidate = (mod as { default?: typeof import('turndown') }).default
    turndownModule = candidate ?? (mod as unknown as typeof import('turndown'))
  }
  return turndownModule
}

/**
 * Excel → JSON：单 Sheet 直接输出数组；多 Sheet 外层按 Sheet 名包装为对象。
 */
export async function excelToJson(buffer: ArrayBuffer): Promise<string> {
  const XLSX = await loadXlsx()
  const workbook = XLSX.read(new Uint8Array(buffer), { type: 'array', raw: false })
  const sheetNames = workbook.SheetNames
  if (sheetNames.length === 0) {
    return '{}'
  }

  if (sheetNames.length === 1) {
    const sheet = workbook.Sheets[sheetNames[0]]
    const json = XLSX.utils.sheet_to_json(sheet, { defval: '' })
    return JSON.stringify(json, null, 2)
  }

  const result: Record<string, unknown[]> = {}
  for (const name of sheetNames) {
    const sheet = workbook.Sheets[name]
    result[name] = XLSX.utils.sheet_to_json(sheet, { defval: '' })
  }
  return JSON.stringify(result, null, 2)
}

/**
 * Excel → Markdown：首行表头 + 分隔行，单元格内换行替换为 <br>。
 */
export async function excelToMarkdown(buffer: ArrayBuffer): Promise<string> {
  const XLSX = await loadXlsx()
  const workbook = XLSX.read(new Uint8Array(buffer), { type: 'array', raw: false })
  const parts: string[] = []

  for (const name of workbook.SheetNames) {
    const sheet = workbook.Sheets[name]
    const data = XLSX.utils.sheet_to_json<unknown[]>(sheet, { header: 1, defval: '', raw: false })
    if (data.length === 0) {
      continue
    }

    if (workbook.SheetNames.length > 1) {
      parts.push(`## ${name}\n`)
    }

    const headers = data[0] ?? []
    if (headers.length === 0) {
      continue
    }

    parts.push('| ' + headers.map((h) => String(h || '')).join(' | ') + ' |')
    parts.push('| ' + headers.map(() => '---').join(' | ') + ' |')

    for (let i = 1; i < data.length; i++) {
      const row = data[i] ?? []
      const cells = headers.map((_, ci) => {
        const val = row[ci] !== undefined ? row[ci] : ''
        return String(val).replace(/\n/g, '<br>')
      })
      parts.push('| ' + cells.join(' | ') + ' |')
    }
    parts.push('')
  }

  return parts.join('\n')
}

/**
 * Word → JSON：按段落提取，trim 后过滤空行。
 */
export async function wordToJson(buffer: ArrayBuffer, fileName: string): Promise<string> {
  const mammoth = await loadMammoth()
  const result = await mammoth.extractRawText({ arrayBuffer: buffer })
  const text = result.value || ''
  const paragraphs = text
    .split('\n')
    .map((line) => line.trim())
    .filter(Boolean)
  return JSON.stringify({ fileName, paragraphs }, null, 2)
}

/**
 * Word → Markdown：mammoth 转 HTML（忽略图片）后交给 turndown。
 */
export async function wordToMarkdown(buffer: ArrayBuffer): Promise<string> {
  const mammoth = await loadMammoth()
  const htmlResult = await mammoth.convertToHtml(
    { arrayBuffer: buffer },
    // mammoth 类型未声明 null；运行时 null 表示忽略图片，与原版行为一致
    { convertImage: null } as unknown as Parameters<typeof mammoth.convertToHtml>[1],
  )
  const html = htmlResult.value || ''
  return htmlToMarkdown(html)
}

/**
 * HTML → Markdown（turndown，独立导出便于测试）。
 */
export async function htmlToMarkdown(html: string): Promise<string> {
  const TurndownService = await loadTurndown()
  const service = new TurndownService({ headingStyle: 'atx', codeBlockStyle: 'fenced' })
  // turndown 7.2.5 的 remove 规则优先级低于内置规则，用 addRule 覆盖 img 规则以移除图片
  service.addRule('img', { filter: 'img', replacement: () => '' })
  return service.turndown(html)
}
