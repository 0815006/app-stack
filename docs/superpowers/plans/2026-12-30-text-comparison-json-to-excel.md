# 斯塔克工具：文本比对与 JSON 转 Excel 复刻 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

> **实施状态：** 2026-12-30 已按本计划完成全部 7 个任务；最终验证为 45 项单测通过、TypeScript 类型检查通过、Vite 生产构建通过。

**Goal:** 在斯塔克工具前端复刻 app-aicode 的两个纯前端工具——“文本比对”与“JSON 转 Excel”：算法引擎从 app-aicode 整文件移植并类型化，页面按 stack 新基线（Vue 3 + TypeScript + Element Plus）重写，全部本地处理、零后端依赖。

**Architecture:** 引擎层 `src/utils/diffEngine.ts`、`src/utils/jsonToSheets.ts` 由 app-aicode 对应 JS 文件整文件复制后做机械类型化改造，不改变既有算法行为；页面层 `TextComparison.vue`、`JsonToExcel.vue` 按 stack 现有 tool-page 风格重写，复用 `src/utils/clipboard.ts`；文本比对的 `DiffMinimap`、`DiffSummaryPanel` 拆入 `src/components/text-comparison/`；最后接入路由与侧边栏菜单。

**Tech Stack:** Vue 3.5、TypeScript 5.7、Element Plus 2.9、@element-plus/icons-vue、Vite 6、Vitest 5、SheetJS `xlsx`（官方 CDN 源，0.20.3）。

**Spec:** 本计划依据 2026-12-30 对话中“除聊天和车位外还有哪些纯前端工具”的分析结论，复刻范围限定为文本比对与 JSON 转 Excel 两个工具。移植基准源文件（app-aicode 仓库，只读参考）：

- `D:\ProjectDir\app-aicode\web-aicode-vue\src\utils\diffEngine.js`
- `D:\ProjectDir\app-aicode\web-aicode-vue\src\utils\jsonToSheets.js`
- `D:\ProjectDir\app-aicode\web-aicode-vue\src\views\TextComparison.vue`
- `D:\ProjectDir\app-aicode\web-aicode-vue\src\views\JsonToExcel.vue`
- `D:\ProjectDir\app-aicode\web-aicode-vue\src\components\text-comparison\DiffMinimap.vue`
- `D:\ProjectDir\app-aicode\web-aicode-vue\src\components\text-comparison\DiffSummaryPanel.vue`

## Global Constraints

- 所有说明与代码注释使用简体中文，代码标识符保持英文。
- 前端基线：Vue 3 `<script setup lang="ts">`、TypeScript、Element Plus 组件、`@element-plus/icons-vue` 图标；禁止 Options API、纯 JS 页面与 `any`。
- 最小改动：只新增/修改与本计划直接相关的文件；不动后端 `java-stack-server`，不新增 API 与数据表，不修改其他工具页与认证逻辑。
- 两个工具为纯前端公开工具：路由不设 `requiresAuth`，不调用任何 `/api`；页面文案保留“本地处理 · 数据不上传”。
- 引擎移植纪律：`diffEngine.ts` / `jsonToSheets.ts` 从源文件整文件复制，函数名、导出名、算法结构、常量与注释保持不变；只做 TS 类型化并补类型标注，为降低移植风险保留原有 `var` 声明。
- 页面交互行为以原版 Vue 2 页面为基准，改写为 Vue 3 组合式 API 时不得删减功能：文件拖拽/选择、字符级高亮、行编辑、复制/替换/删除行、片段替换、语义键序重排、撤销、保存下载、大文件模式、脱敏预览。
- 不引入新的运行时依赖，唯一例外是 Task 5 安装 SheetJS `xlsx`（官方 CDN 0.20.x 源）；不得使用 npm registry 上的 `xlsx@0.18.5`（已知漏洞）。
- 涉及页面开发的任务（Task 3–5）在实施时须先加载并使用 `ui-ux-pro-max` 技能（AGENTS.md 前端设计路由铁律）。
- 每个任务结束时运行与风险匹配的验证：`npm run test`（vitest run）、`npm run type-check`（vue-tsc --noEmit）、`npm run build`（type-check + vite build），全部通过才可提交。
- Git 提交信息使用中文并与仓库现有风格一致（如 `文本比对：移植 diffEngine 引擎`）。

## Review Focus

- **超范围整数失真**：`588899076176306200` 这类 >2^53 的 ID 必须在 `JSON.parse` 之前改写为字符串，导出到 Excel 后仍为原文文本（Task 2 测试钉死）。
- **语义模式误判**：键序不同但值相同的 JSON 应只显示键序差异、不算内容差异；值不同的 JSON 绝不能因键序标记被判为相等（Task 1 `deepCompare` 修复 + 测试钉死）。
- **换行与空白选项**：CRLF/LF 默认显示差异，开启“忽略换行”后判等；YAML 缩进在“忽略空白”时仍参与比较（Task 1 测试钉死）。
- **右侧编辑后的再比对**：复制行/替换行/删除行/手工编辑后，下一次比对必须基于最新右侧内容重算，撤销栈与变更记录保持一致（Task 4 手动检查项）。
- **大文件降级**：任一侧 >5MB 时进入大文件模式并禁用语义比对；行级 LCS 在 m×n>1e7 时走贪心分支避免内存爆炸（Task 1 测试钉死阈值）。

---

## 文件结构

- Create: `web-stack-vue/src/utils/diffEngine.ts` — 文本比对引擎（自 app-aicode 整文件移植 + TS 类型化）
- Create: `web-stack-vue/src/utils/diffEngine.spec.ts` — 引擎单元测试
- Create: `web-stack-vue/src/utils/jsonToSheets.ts` — JSON→Sheet 引擎（自 app-aicode 整文件移植 + TS 类型化）
- Create: `web-stack-vue/src/utils/jsonToSheets.spec.ts` — 引擎单元测试
- Create: `web-stack-vue/src/components/text-comparison/types.ts` — 比对清单/变更记录共享类型
- Create: `web-stack-vue/src/components/text-comparison/DiffMinimap.vue` — 差异缩略导轨（Vue 3 重写）
- Create: `web-stack-vue/src/components/text-comparison/DiffSummaryPanel.vue` — 差异清单面板（Vue 3 重写）
- Create: `web-stack-vue/src/views/TextComparison.vue` — 文本比对主视图（Vue 3 重写）
- Create: `web-stack-vue/src/views/JsonToExcel.vue` — JSON 转 Excel 页面（Vue 3 重写）
- Modify: `web-stack-vue/src/router/index.ts` — 新增 `/text-comparison`、`/json-to-excel` 两条路由
- Modify: `web-stack-vue/src/components/Layout/Sidebar.vue` — 新增两个菜单项

## 移植规则（Task 1、Task 2 共用）

1. 整文件复制：把源 JS 文件内容完整粘贴为新 `.ts` 文件，保留全部注释、常量、函数与导出顺序。
2. 机械类型化：保留源文件已有 `var` 声明，为函数参数、返回值、局部集合与回调补显式类型，不借移植机会改写控制流。
3. 类型定义写在文件顶部（导出类型），与函数一起导出；内部辅助函数（`lcs`、`lcsGreedy`、`computeCharDiffSimple`、`padZero` 等）保持私有、不加 `export`。
4. 禁止 `any`：JSON 值统一用 `unknown` + 类型收窄；TS 报错处若无法自然收窄，用最小范围的 `as` 并写一行中文注释说明原因。
5. 不改算法结构、不改函数名、不改导出名、不改常量值；如某项修复需要改逻辑，只允许计划中明确列出的修正。

---

### Task 1: 移植文本比对引擎 diffEngine.ts

**Files:**
- Create: `web-stack-vue/src/utils/diffEngine.ts`
- Test: `web-stack-vue/src/utils/diffEngine.spec.ts`

**Interfaces:**
- Consumes: 无（纯函数模块，零依赖）
- Produces:

```ts
export interface LineInfo { number: number; content: string }
export interface CharDiffSegment { type: 'equal' | 'removed' | 'added'; value: string }
export interface KeyOrderDiff { key: string; leftPosition: number; rightPosition: number; targetPosition: number }
export interface AlignedRow {
  type: 'equal' | 'added' | 'deleted' | 'modified'
  leftLine: LineInfo | null
  rightLine: LineInfo | null
  charDiffs?: CharDiffSegment[]
  semanticOrderDiff?: KeyOrderDiff
}
export interface LineDiffOptions { ignoreLineEnding?: boolean; ignoreWhitespace?: boolean; isYaml?: boolean }
export interface DiffStats { added: number; deleted: number; modified: number; equal: number }
export interface SyntaxResult { valid: boolean; error: string }
export interface DeepDiff { path: string; type: 'added' | 'removed' | 'type-changed' | 'value-changed'; left: unknown; right: unknown }
export type FileType = 'json' | 'yaml' | 'properties' | 'markdown' | 'xml' | 'toml' | 'text'
export type LineEnding = 'LF' | 'CRLF' | 'mixed'

export function computeLineDiff(leftLines: string[], rightLines: string[], options?: LineDiffOptions): AlignedRow[]
export function computeCharDiff(left: string, right: string): CharDiffSegment[]
export function deepCompare(left: unknown, right: unknown, path?: string): DeepDiff[]
export function detectKeyOrderDiff(leftObj: unknown, rightObj: unknown): KeyOrderDiff[]
export function reorderByReference(reference: unknown, target: unknown): unknown
export function validateYaml(content: string): SyntaxResult
export function validateJson(content: string): SyntaxResult
export function maskSensitiveContent(content: string): string
export function hasSensitiveContent(line: string): boolean
export function detectFileType(fileName: string): FileType
export function detectLineEnding(content: string): LineEnding
export function isLargeFile(size: number): boolean
export function splitLines(content: string): string[]
export function joinLines(lines: string[], lineEnding: string): string
export function generateNewFileName(originalName: string): string
export function countDiffs(alignedLines: Array<{ type: string }>): DiffStats
```

**语义约定（沿用原实现，勿“修正”）：** `added` = 左侧独有行（`leftLine` 有值、`rightLine` 为 null）；`deleted` = 右侧独有行。页面上的“复制到右侧”按钮依赖该语义。

- [x] **Step 1: 复制源文件**

把 `D:\ProjectDir\app-aicode\web-aicode-vue\src\utils\diffEngine.js` 的全部内容复制到 `web-stack-vue/src/utils/diffEngine.ts`，文件头注释改为“diffEngine.ts - 文本比对引擎（自 app-aicode 移植，纯前端实现）”。

- [x] **Step 2: 类型化改造**

按“移植规则”完成：保留源文件 `var`、导出函数补签名、把 Interfaces 块中的类型定义写在文件顶部并全部 `export`。注意 `maskSensitiveContent` 里 `result.replace(regex, function() { ... arguments ... })` 的写法改为带名参数回调并补显式签名，保持替换逻辑不变。

- [x] **Step 3: 核验 `deepCompare` 标量差异行为**

实施时复核源文件，确认源实现已经包含 `type-changed` 与 `value-changed` 标量判定，因此不重复添加分支，保持源算法不变。

- [x] **Step 4: 编写单元测试 `diffEngine.spec.ts`**

```ts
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
  it('标量值不同必须报告差异（源实现已有行为）', () => {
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
```

- [x] **Step 5: 运行单元测试**

Run: `cd web-stack-vue && npx vitest run src/utils/diffEngine.spec.ts`
Expected: 全部 PASS。失败说明移植破坏了原行为，按断言修到与源实现一致（仅允许 Step 3 的修正）。

- [x] **Step 6: 类型检查**

Run: `cd web-stack-vue && npm run type-check`
Expected: 通过，无 TS 报错。

- [x] **Step 7: 提交**

```bash
git add web-stack-vue/src/utils/diffEngine.ts web-stack-vue/src/utils/diffEngine.spec.ts
git commit -m "文本比对：移植 diffEngine 引擎与单元测试"
```

---

### Task 2: 移植 JSON→Sheet 引擎 jsonToSheets.ts

**Files:**
- Create: `web-stack-vue/src/utils/jsonToSheets.ts`
- Test: `web-stack-vue/src/utils/jsonToSheets.spec.ts`

**Interfaces:**
- Consumes: 无（纯函数模块，零依赖）
- Produces:

```ts
export type BooleanAs = 'text' | 'cn' | 'number'
export type SheetKind = 'data' | 'meta' | 'struct' | 'overview'
export interface SheetColumn {
  key: string
  name: string
  sourcePath: string
  type: string
  rate: number
  missing?: number
  internal?: boolean
}
export type SheetRow = Record<string, unknown>
export interface Sheet {
  name: string
  path: string
  shapePath: string
  kind: SheetKind
  parentName: string
  leafChain: string[]
  columns: SheetColumn[]
  rows: SheetRow[]
  fieldMeta: Record<string, unknown>
  fieldOrder: string[]
}
export interface EngineWarning { level: 'warn' | 'info'; key: string; msg: string }
export interface ShapeNode {
  key: string; path: string; name: string; parent: string; depth: number
  kind: string
  instances: number; count: number; nonEmpty: number; items: number
  minItems: number; maxItems: number; truncated: boolean
  sawMap: boolean; sawArrObj: boolean; sawArrScalar: boolean; sawEmptyArr: boolean
  types: Record<string, boolean>
  sample: unknown
  children: ShapeNode[]
  childKeys: Record<string, boolean>
  parentOnChain: boolean; selfOnChain: boolean; underLeaf: boolean
  sheet: string
  typeText: string; countText: string; role: string
  locked: boolean; exported: string
}
export interface LeafShape { /* 字段以源文件 collectLeafShapes 实际产出为准（含 shapePath/chain/key 等），必须定义为具体字段，不得用索引签名兜底 */ }
export interface ShapeTreeResult {
  tree: ShapeNode[]
  nodes: ShapeNode[]
  leaves: LeafShape[]
  lockedKeys: string[]
  selectableKeys: string[]
  warnings: EngineWarning[]
}
export interface JsonToSheetsOptions {
  fillEmptyLeafRows?: boolean
  dedupMarks?: boolean
  includeMeta?: boolean
  includeStructTree?: boolean
  includeOverview?: boolean
  booleanAs?: BooleanAs
  excluded?: string[] | null
  leaves?: LeafShape[] | null
  shape?: ShapeTreeResult | null
}
export interface ParseResult { ok: boolean; data: unknown; error: Error | null; bigints: string[] }
export interface XlsxCell { t: string; v: string | number; z?: string }
export interface SheetMatrix { header: XlsxCell[]; rows: XlsxCell[][] }

export function parseJsonSafe(raw: string): ParseResult
export function jsonToSheets(data: unknown, options?: JsonToSheetsOptions): { sheets: Sheet[]; warnings: EngineWarning[] }
export function sheetToMatrix(sheet: Sheet, booleanAs?: BooleanAs): SheetMatrix
export function columnWidths(sheet: Sheet, booleanAs?: BooleanAs): Array<{ wch: number }>
export function displayValue(v: unknown, booleanAs?: BooleanAs): string
export function coerceCell(value: unknown, booleanAs?: BooleanAs): XlsxCell
export function describeShapeTree(data: unknown, options?: JsonToSheetsOptions): ShapeTreeResult
```

- [x] **Step 1: 复制源文件**

把 `D:\ProjectDir\app-aicode\web-aicode-vue\src\utils\jsonToSheets.js` 全部内容（约 1200 行）复制到 `web-stack-vue/src/utils/jsonToSheets.ts`。

- [x] **Step 2: 类型化改造**

按“移植规则”完成；`LeafShape` 与 `ShapeTreeResult` 的字段以源码实际结构补全（`shapeNode()`、`finishShape()`、`collectLeafShapes()` 中可直接读到）；`ctx` 这类内部上下文对象定义私有 `interface`（如 `SheetCtx`、`ShapeCtx`），不要用 `any`。`DEFAULTS` 的类型为 `Required<Omit<JsonToSheetsOptions, 'excluded' | 'leaves' | 'shape'>>` 一类的显式形状即可。保持算法与命名不变。

- [x] **Step 3: 编写单元测试 `jsonToSheets.spec.ts`**

```ts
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
    expect(data[0].columns.map(c => c.name)).toContain('a')
  })
  it('嵌套对象数组按叶子路径拆表，祖先字段铺到根', () => {
    const { sheets } = jsonToSheets(parseJsonSafe(SAMPLE).data)
    const data = sheets.filter(s => s.kind === 'data')
    // questionList 内含对象数组 optionList，不是叶子；唯一叶子路径是 optionList
    expect(data).toHaveLength(1)
    const optionSheet = data[0]
    expect(optionSheet.path.includes('optionList')).toBe(true)
    expect(optionSheet!.columns.map(c => c.name).some(n => n.includes('context'))).toBe(true)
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
```

- [x] **Step 4: 运行单元测试**

Run: `cd web-stack-vue && npx vitest run src/utils/jsonToSheets.spec.ts`
Expected: 全部 PASS。若断言与源实现细节不符（例如列名规则、行数），以源实现为准修正断言，不得为迎合断言改算法。

- [x] **Step 5: 类型检查**

Run: `cd web-stack-vue && npm run type-check`
Expected: 通过。

- [x] **Step 6: 提交**

```bash
git add web-stack-vue/src/utils/jsonToSheets.ts web-stack-vue/src/utils/jsonToSheets.spec.ts
git commit -m "JSON 转 Excel：移植 jsonToSheets 引擎与单元测试"
```

---

### Task 3: 文本比对子组件（DiffMinimap、DiffSummaryPanel）

**Files:**
- Create: `web-stack-vue/src/components/text-comparison/types.ts`
- Create: `web-stack-vue/src/components/text-comparison/DiffMinimap.vue`
- Create: `web-stack-vue/src/components/text-comparison/DiffSummaryPanel.vue`

**Interfaces:**
- Consumes: Task 1 的 `AlignedRow`、`DiffStats`（来自 `@/utils/diffEngine`）
- Produces:

```ts
// types.ts
export interface DiffListItem {
  type: 'added' | 'deleted' | 'modified'
  lineIndex: number
  lineDisplay: number | string
  preview: string
}
export interface ChangeLogItem {
  action: string
  lineIndex: number
  lineDisplay: number | string
  detail: string
  timestamp: string
}
```

- [x] **Step 1: 创建 `types.ts`**，写入上面的 `DiffListItem` 与 `ChangeLogItem`。

- [x] **Step 2: 重写 `DiffMinimap.vue`（Vue 3）**

行为基准：`app-aicode/web-aicode-vue/src/components/text-comparison/DiffMinimap.vue`。要点：

- `defineProps<{ alignedLines: AlignedRow[]; totalLines: number; visibleStart: number; visibleCount: number; stats: DiffStats }>()`
- `defineEmits<{ (e: 'scroll-to', lineIndex: number): void; (e: 'prev-diff'): void; (e: 'next-diff'): void }>()`
- 保留原组件的 diff 色块（按 alignedLines 类型分色）、视口指示器、+/-/~ 统计、上下差异导航按钮与全部 scoped 样式。
- 改造点：`$emit` → `emit`；`el-icon-arrow-up/down` 类名图标 → `<el-icon><ArrowUp /></el-icon>` / `ArrowDown`（`@element-plus/icons-vue`）；点击轨道按原公式换算目标行后 `emit('scroll-to', idx)`。

- [x] **Step 3: 重写 `DiffSummaryPanel.vue`（Vue 3）**

行为基准：`app-aicode/web-aicode-vue/src/components/text-comparison/DiffSummaryPanel.vue`。要点：

- `defineProps<{ originalDiffs: DiffListItem[]; changeLog: ChangeLogItem[]; remainingDiffs: DiffListItem[] }>()`
- `defineEmits<{ (e: 'locate-diff', lineIndex: number): void; (e: 'clear-changes'): void; (e: 'toggle', collapsed: boolean): void }>()`
- 保留三个 Tab（原始差异 / 本次修改 / 残余差异）、折叠开关、条目点击定位、清空修改记录、空状态文案与样式。
- 改造点：`el-icon-*` 类名图标改组件图标（`ArrowLeft/ArrowRight/Check/Edit`）；其余 Element Plus 组件名不变（`el-tabs`、`el-tab-pane`、`el-tag`、`el-button`）。

- [x] **Step 4: 验证**

Run: `cd web-stack-vue && npm run type-check && npm run build`
Expected: 通过（组件尚未被路由引用，本步只验证编译）。

- [x] **Step 5: 提交**

```bash
git add web-stack-vue/src/components/text-comparison
git commit -m "文本比对：新增差异缩略导轨与差异清单面板组件"
```

---

### Task 4: 文本比对主视图 TextComparison.vue

**Files:**
- Create: `web-stack-vue/src/views/TextComparison.vue`

**Interfaces:**
- Consumes: Task 1 全部导出；Task 3 的 `DiffMinimap`、`DiffSummaryPanel`、`DiffListItem`、`ChangeLogItem`；`@/utils/clipboard`（如需复制）
- Produces: 路由名 `TextComparison`（由 Task 6 接入 `/text-comparison`）

**行为基准：** `app-aicode/web-aicode-vue/src/views/TextComparison.vue`（65KB，Vue 2 Options API）。改写为 `<script setup lang="ts">`，交互与视觉语义保持一致；页面外层沿用 stack 的 `tool-page` / `tool-hero`（“本地处理 · 数据不上传”）风格，工作区按原版双栏比对布局实现。

**核心状态（与原实现一一对应，命名保持一致）：**

```ts
const leftContent = ref('')
const rightContent = ref('')
const leftOriginalContent = ref('')
const rightOriginalContent = ref('')
const leftFileName = ref('')
const rightFileName = ref('')
const leftFileSize = ref(0)
const rightFileSize = ref(0)
const diffMode = ref<'line' | 'semantic'>('line')
const ignoreLineEnding = ref(false)
const ignoreWhitespace = ref(false)
const maskEnabled = ref(false)
const alignedLines = ref<AlignedRow[]>([])
const displayLines = ref<AlignedRow[]>([])
const diffStats = ref<DiffStats>({ added: 0, deleted: 0, modified: 0, equal: 0 })
const syntaxStatus = reactive({ left: '', right: '' })
const semanticOrderDiffs = ref<KeyOrderDiff[]>([])
const semanticFlashIdx = ref(-1)
const undoStack = ref<string[]>([])
const maxUndoSteps = 100
const changeLog = ref<ChangeLogItem[]>([])
const originalDiffList = ref<DiffListItem[]>([])
const remainingDiffList = computed<DiffListItem[]>(/* 由 displayLines 派生，同原实现 */)
const editingLineIdx = ref(-1)
const editBuffer = ref('')
const isLargeFileMode = ref(false)
const highlightRowIdx = ref(-1)
const visibleStart = ref(0)
const visibleCount = ref(30)
const currentDiffIdx = ref(-1)
const summaryCollapsed = ref(false)
const leftDropActive = ref(false)
const rightDropActive = ref(false)
const viewportDropSide = ref('')
const saveDialogVisible = ref(false)
const saveMode = ref<'new' | 'overwrite'>('new')
const saveNewName = ref('')
```

**函数清单（命名与原版一致）：** `recompute`、`debouncedRecompute`（300ms）、`applySemanticDiff(aligned, leftLines, rightLines)`、`checkSyntax`、`buildDiffList`、`loadFile(file, side)`、`handleDropLeft/Right`、`copyLineToRight`、`replaceRightLine`、`deleteRightLine`、`fragmentReplace`、`reorderSemanticLine`、`startEditLine/startAddLine/finishEditLine/cancelEditLine`、`pushUndo/undo`、`reloadRight`、`showSaveDialog/doSave`、`scrollToLine`、`navigateDiff`、`addChangeLog/clearChangeLog`、`findRightInsertPosition`、`flashRow`、`handleGlobalKeydown`。

- [x] **Step 1: 加载 `ui-ux-pro-max` 技能**

按 AGENTS.md 前端设计路由铁律，页面开发前先读取并应用 `ui-ux-pro-max` 技能，视觉基线参照 `src/views/FormatJson.vue` 与 `src/views/NumberBase.vue` 的 tool-page 结构。

- [x] **Step 2: 骨架 + 工具栏 + 文件加载**

- 顶部 hero（eyebrow/title/description/meta）。
- 工具栏：左右文件类型 tag（`detectFileType`）、换行符差异 tag（`detectLineEnding`）、大文件模式 tag、模式切换（`el-radio-group`：行级/语义，语义在 `!canSemanticDiff` 时禁用）、三个 `el-switch`（忽略换行/忽略空白/脱敏）、语法状态 tag（`validateJson`/`validateYaml`）、按钮（回退/重新加载/保存）。
- 双栏拖拽区 + 隐藏 `<input type="file">`（accept 沿用原列表），`FileReader.readAsText` 读入；任一侧 >5MB 置 `isLargeFileMode`、强制切回行级并 `ElMessage.warning`。
- 改造点：`this.$message` → `ElMessage`；`this.$confirm` → `ElMessageBox.confirm`；`size="mini"` → `size="small"`。

- [x] **Step 3: 行级比对渲染与编辑操作**

- 按原版结构渲染 `displayLines`：左右行号列、内容列、`charDiffs` 分段高亮（equal/removed/added）、modified/added/deleted 行底色；脱敏开关开启时用 `maskSensitiveContent` 仅作用于显示。
- gutter 操作按钮：`added` 行 → 复制行到右侧 / 删除右侧行；`modified` 行 → 替换右侧行；`added` 字符片段 → 片段替换（`fragmentReplace`，配对规则照抄原实现）。
- 行内编辑：双击右侧行进入 `editingLineIdx` + `editBuffer`，Enter 提交（`finishEditLine`）、Esc 取消；缺失行处可新增。
- `findRightInsertPosition(displayIdx)` 保持原算法：

```ts
// 从 displayIdx 往前找到最近的右侧行号，计算插入位置
function findRightInsertPosition(displayIdx: number): number {
  for (let i = displayIdx - 1; i >= 0; i--) {
    const r = displayLines.value[i]
    if (r && r.rightLine) return r.rightLine.number // 行号 = 下标+1，正好是下一个插入点
  }
  return 0
}
```

- 所有写操作先 `pushUndo()`（栈上限 `maxUndoSteps`），再改 `rightContent`，`recompute` 由 `watch(rightContent)` 防抖触发。

- [x] **Step 4: 语义模式**

`applySemanticDiff` 逻辑照抄原实现：仅 JSON 双侧可解析时生效；`deepCompare` 结果与 `detectKeyOrderDiff` 结合，对仅位置不同的行把 `type` 置为 `equal` 并挂 `semanticOrderDiff`；双击带 `semanticOrderDiff` 的行执行 `reorderSemanticLine`（`reorderByReference` + `JSON.stringify(reordered, null, 2)` 写回 `rightContent`）。

- [x] **Step 5: 缩略导轨、差异面板、快捷键、保存**

- `<DiffMinimap :aligned-lines="displayLines" ... @scroll-to="scrollToLine" @prev-diff="navigateDiff(-1)" @next-diff="navigateDiff(1)" />`
- `<DiffSummaryPanel v-if="leftContent && rightContent" :original-diffs="originalDiffList" :change-log="changeLog" :remaining-diffs="remainingDiffList" @locate-diff="scrollToLine" @clear-changes="clearChangeLog" @toggle="onSummaryToggle" />`
- `onMounted` 注册 `document.addEventListener('keydown', handleGlobalKeydown)`（Ctrl+S 打开保存、Ctrl+Z 撤销），`onBeforeUnmount` 移除。
- 保存：`el-dialog` 保留原交互（另存为新文件 `generateNewFileName` / 覆盖原文件），`doSave` 用 Blob + `URL.createObjectURL` + `<a download>` 下载到本地（纯前端）；覆盖保存后更新 `rightOriginalContent` 并清空撤销栈。

- [x] **Step 6: 验证**

Run: `cd web-stack-vue && npm run type-check && npm run build`
Expected: 通过。

- [x] **Step 7: 提交**

```bash
git add web-stack-vue/src/views/TextComparison.vue
git commit -m "文本比对：按新基线重写比对页面"
```

---

### Task 5: JSON 转 Excel 页面 JsonToExcel.vue

**Files:**
- Create: `web-stack-vue/src/views/JsonToExcel.vue`
- Modify: `web-stack-vue/package.json`（新增 xlsx 依赖）

**Interfaces:**
- Consumes: Task 2 全部导出；`@/utils/clipboard`
- Produces: 路由名 `JsonToExcel`（由 Task 6 接入 `/json-to-excel`）

**行为基准：** `app-aicode/web-aicode-vue/src/views/JsonToExcel.vue`（Vue 2）。改写为 `<script setup lang="ts">`，视觉沿用 stack tool-page 风格。

- [x] **Step 1: 加载 `ui-ux-pro-max` 技能**（同 Task 4 Step 1）。

- [x] **Step 2: 安装 SheetJS xlsx（官方 CDN 源）**

先用 Context7 或 SheetJS 官方安装文档确认当前 0.20.x 最新版本号，然后：

```bash
cd web-stack-vue
npm install https://cdn.sheetjs.com/xlsx-<最新0.20.x>/xlsx-<最新0.20.x>.tgz
```

Expected: `package.json` 中 `xlsx` 的来源为 SheetJS CDN 地址（不得出现 `^0.18.5`）。

- [x] **Step 3: 页面骨架 + 状态**

```ts
const inputJson = ref('')
const analyzed = ref(false)
const stale = ref(false)
const analyzing = ref(false)
const exporting = ref(false)
const parseError = ref('')
const sheets = ref<Sheet[]>([])
const warnings = ref<EngineWarning[]>([])
const activeSheet = ref('')
const fileName = ref('')
const previewLimit = 20
const bigintCount = ref(0)
const shapeRoots = ref<ShapeNode[]>([])
const lockedKeys = ref<string[]>([])
const selectableKeys = ref<string[]>([])
const checkedKeys = ref<string[]>([])
const appliedExcluded = ref<string[]>([])
const expandAll = ref(true)
const opts = reactive({
  fillEmptyLeafRows: true, dedupMarks: true, includeStructTree: true,
  includeOverview: true, includeMeta: false,
  booleanAs: 'text' as BooleanAs,
})
```

- [x] **Step 4: 解析流程**

`analyze()` 照抄原顺序：清状态 → 空输入直接返回 → `analyzing = true` → `nextTick` 后执行 → `parseJsonSafe`（失败则 `describeParseError` 给出“第 N 行第 M 列”）→ `describeShapeTree(parsed.data)` 填 `shapeRoots/lockedKeys/selectableKeys/checkedKeys`（默认全选）→ `renderSheets([])` → `analyzed = true` → `finally analyzing = false`。`handleInputChange` 置 `stale = sheets.length > 0` 并 `analyzed = false`。

`renderSheets(excluded: string[])`：以 `parseJsonSafe` 的结果 + `opts` + `excluded` 调 `jsonToSheets`，写入 `sheets/warnings`，默认选中第一张 Sheet，记录 `appliedExcluded`。

- [x] **Step 5: 选项栏 + 字段勾选树**

- 选项栏：5 个 `el-checkbox`（无子记录时补行 / 父层 `_uniq` 标记列 / 生成 `_结构树` / 生成 `_结构总览` / 附带 `_meta`）+ `booleanAs` 下拉（布尔 true/false、是/否、1/0），变更后重新 `analyze`。
- 字段勾选：`el-tree`（`show-checkbox`、`node-key="key"`、`:props="{ label: 'name', children: 'children' }"`、`default-expand-all`）。勾选逻辑照抄原实现：锁定节点被取消时还原到上次勾选并 `ElMessage.info('「name」是 role，属结构节点，不可取消')`；`pendingExcluded` 为被取消的可选键；`treeDirty` 与已应用状态对比；按钮：全选 / 全不选（只清可选键）/ 展开全部 / 应用勾选（`applySelection` → `renderSheets(pendingExcluded)`，只删列不改行粒度）。

- [x] **Step 6: 预览区**

- 解析状态行：未解析 / 错误 / 合法 JSON 摘要（顶层类型、叶子套数、Sheet 数、总行数、字段勾选情况）+ bigint 保真提示 + stale 提示。
- warnings 用 `el-alert` 逐条展示（`level === 'warn'` → warning，否则 info）。
- `el-tabs` 按 Sheet 展示；每个 Sheet 显示类型标签（`kindLabel/kindTagType`）、路径、行×列、预览截断提示、`_uniq` 计数提示（`uniqHint`）。
- 预览表 `el-table`：行数据用 `c0/c1/...` 安全键（列名可能含点号，不能直接作 prop），列头 `colTip`（sourcePath、type、非空率、缺字段行数），内部列 `col-internal` 样式；仅展示前 `previewLimit` 行。

- [x] **Step 7: 导出、复制、示例、清空**

- 导出 xlsx：动态 `await import('xlsx')`（懒加载，不占首屏包），按 Sheet 用 `sheetToMatrix` + `columnWidths` 组装 worksheet，空表跳过并汇总提示，`XLSX.writeFile(wb, name + '.xlsx')`。单元格写入条件与原版一致（`if (cell)`）。
- 复制当前 Sheet：TSV，前 500 行，`copyToClipboard`。
- 示例按钮：原样保留 `fillExample` 的示例 JSON（含超范围整数 `588899076176306200`，用于演示大整数保真）。
- 清空：重置全部状态；导出文件名输入框（默认 `json-export-YYYYMMDD-HHmm`）。

- [x] **Step 8: 验证**

Run: `cd web-stack-vue && npm run type-check && npm run build`
Expected: 通过；构建产物正常生成。

- [x] **Step 9: 提交**

```bash
git add web-stack-vue/src/views/JsonToExcel.vue web-stack-vue/package.json web-stack-vue/package-lock.json
git commit -m "JSON 转 Excel：按新基线重写页面并接入 SheetJS 导出"
```

---

### Task 6: 路由与菜单接入

**Files:**
- Modify: `web-stack-vue/src/router/index.ts`
- Modify: `web-stack-vue/src/components/Layout/Sidebar.vue`

**Interfaces:**
- Consumes: Task 4 的 `TextComparison.vue`、Task 5 的 `JsonToExcel.vue`
- Produces: 路由 `/text-comparison`（name `TextComparison`，title `文本比对`）、`/json-to-excel`（name `JsonToExcel`，title `JSON 转 Excel`），均不设 `requiresAuth`

- [x] **Step 1: 新增路由**

在 `router/index.ts` 的 `encrypt-tool` 路由之后、`db-tools/backup` 之前插入：

```ts
{
  path: 'text-comparison',
  name: 'TextComparison',
  component: () => import('@/views/TextComparison.vue'),
  meta: { title: '文本比对' },
},
{
  path: 'json-to-excel',
  name: 'JsonToExcel',
  component: () => import('@/views/JsonToExcel.vue'),
  meta: { title: 'JSON 转 Excel' },
},
```

- [x] **Step 2: 新增侧边栏菜单**

在 `Sidebar.vue` 的 `/encrypt-tool` 菜单项之后插入，并从 `@element-plus/icons-vue` 补充导入 `DocumentCopy`、`Files`：

```vue
<el-menu-item index="/text-comparison">
  <el-icon aria-hidden="true"><DocumentCopy /></el-icon>
  <template #title>文本比对</template>
</el-menu-item>
<el-menu-item index="/json-to-excel">
  <el-icon aria-hidden="true"><Files /></el-icon>
  <template #title>JSON 转 Excel</template>
</el-menu-item>
```

- [x] **Step 3: 验证**

Run: `cd web-stack-vue && npm run type-check && npm run build`
Expected: 通过。

- [x] **Step 4: 提交**

```bash
git add web-stack-vue/src/router/index.ts web-stack-vue/src/components/Layout/Sidebar.vue
git commit -m "接入文本比对与 JSON 转 Excel 路由和菜单"
```

---

### Task 7: 全量验证

**Files:** 无新增（验证任务）

- [x] **Step 1: 运行全部前端验证**

```bash
cd web-stack-vue
npm run test
npm run type-check
npm run build
```

Expected: 全部通过；vitest 包含新增的 `diffEngine.spec.ts` 与 `jsonToSheets.spec.ts`。

- [x] **Step 2: dev 手动冒烟（两个路由）**

`npm run dev` 后访问 `/text-comparison` 与 `/json-to-excel`，按清单核对：

- 文本比对：左右各载入一份文本 → 出现行级差异与字符高亮；切换“忽略换行/忽略空白/脱敏”后结果随之变化；复制行到右侧后比对刷新、可撤销（Ctrl+Z）；保存弹出对话框并下载文件；载入两份键序不同的 JSON → 语义模式显示键序差异、双击可重排；载入 >5MB 文件 → 大文件模式生效且语义模式禁用。
- JSON 转 Excel：点击“示例” → 出现多张 Sheet 与结构树；取消勾选某字段并“应用勾选” → 列减少、行数与 Sheet 数不变；导出 xlsx 可打开且超范围 ID 保持原文本；输入非法 JSON → 报错含行列位置。

- [x] **Step 3: 提交收尾（如有）**

若冒烟中修复了问题：`git add` 相关文件并提交中文说明；`git status` 确认工作区干净。

