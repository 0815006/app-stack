# 斯塔克工具 Excel 转 SQL Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在斯塔克工具前端新增独立的“Excel 转 SQL”页面：本地解析 Excel/CSV，选择表头行与字段映射，按用户选择的数据库方言生成批量 INSERT 语句并下载 `.sql` 文件。

**Architecture:** 纯函数引擎 `src/utils/excelToSql.ts` 负责表格抽取、类型推断、标识符/字符串转义与批量 INSERT 生成；`src/utils/excelFile.ts` 负责文件字节解码与 SheetJS 解析；页面 `src/views/ExcelToSql.vue` 组合上传、Sheet 选择、表头选择、字段映射、选项、预览与导出，复杂表格拆入 `src/components/excel-sql/`。全部处理在浏览器完成，不调用任何后端接口。

**Tech Stack:** Vue 3.5、TypeScript 5.7、Element Plus 2.9、@element-plus/icons-vue、Vite 6、Vitest 5、SheetJS `xlsx` 0.20.3（已有依赖，动态 import）。

**Spec:** 本计划依据 2026-12-31 对话确认的一期范围：方言由用户选择（MySQL 8.4 默认、PostgreSQL、GaussDB Oracle 兼容），MySQL 8.4 下方提示“MySQL 兼容数据库（含 TDSQL）通用”，PostgreSQL 同时覆盖 GaussDB PostgreSQL 兼容模式；每次只处理一个 Sheet，默认只生成 INSERT，可选同时生成 CREATE TABLE，表中文名仅作为表注释；空值策略可选且默认空字符串，生成过程显示进度条，独立页面不影响其他功能。

## Global Constraints

- 所有说明与代码注释使用简体中文，代码标识符保持英文。
- 仅前端改动：不修改 `java-stack-server`，不新增 API、数据表或依赖，不修改其他工具页与认证逻辑。
- 新增路由 `/excel-to-sql`，`meta` 只有 `title: 'Excel 转 SQL'`，不设 `requiresAuth`，不调用 `/api`。
- 页面使用 Vue 3 `<script setup lang="ts">`、TypeScript、Element Plus 与 `@element-plus/icons-vue`，禁止 `any`。
- 页面开发遵循 `ui-ux-pro-max`：进度条带 `aria-live` 文案、错误信息可被读屏获取、加载态与禁用态明确、响应式两栏在窄屏折叠为单栏。
- 默认只生成 `INSERT` 语句；用户显式勾选后追加 `CREATE TABLE` 与注释语句，任何情况下都不生成 `DROP`、`TRUNCATE`、`DELETE`、`UPDATE`。
- 数据值按原文保留，不 trim；只有全空白单元格按“空值”处理。
- 文件大小上限 20MB，有效数据行软上限 50,000 行（提示性能）、硬上限 200,000 行（拒绝生成）。
- 每个任务结束运行与风险匹配的验证；最终必须运行 `npm run test`、`npm run type-check`、`npm run build` 并全部通过。
- Git 提交信息使用中文并与仓库现有风格一致。

## Review Focus

- **长数字与前导零**：超过 15 位、被 Excel 存为数值的 ID 不能静默丢精度；`00123` 必须保持文本而不是推断成整数。
- **CSV 编码与引号**：Excel 导出的 GBK/GB18030 CSV 不能乱码；带引号、逗号、换行和制表符的字段不能被拆错列。
- **表头与空行**：表头前有标题/说明行、尾部有空白行时，有效记录数与实际生成的 VALUES 行数必须一致。
- **SQL 转义**：单引号、反斜杠、换行、Unicode/Emoji 与反引号/双引号标识符在各方言下都必须正确转义，空值策略必须与用户选项一致。
- **异常文件与大文件**：空文件、损坏文件、超限文件、无标题行、无有效数据时必须给出明确提示且不生成半截 SQL；生成大文件时进度条必须持续更新且 UI 不假死。

---

## 文件结构

- Create: `web-stack-vue/src/utils/excelToSql.ts` — 表格模型、类型推断、转义、批量 INSERT 生成（纯函数，无 xlsx 依赖）
- Create: `web-stack-vue/src/utils/excelToSql.spec.ts` — 引擎单元测试
- Create: `web-stack-vue/src/utils/excelFile.ts` — 文件校验、CSV 解码/分隔符识别、SheetJS 解析、长数字与日期保真
- Create: `web-stack-vue/src/utils/excelFile.spec.ts` — 解析层单元测试
- Create: `web-stack-vue/src/components/excel-sql/RawDataPreview.vue` — 原始行预览（用于确认表头行）
- Create: `web-stack-vue/src/components/excel-sql/ColumnMappingTable.vue` — 字段映射编辑表
- Create: `web-stack-vue/src/views/ExcelToSql.vue` — 独立工具页
- Modify: `web-stack-vue/src/router/index.ts` — 新增 `/excel-to-sql` 路由
- Modify: `web-stack-vue/src/components/Layout/Sidebar.vue` — 新增“Excel 转 SQL”菜单项

## 一期锁定决策

| 决策项 | 取值 |
| --- | --- |
| 数据库方言 | 用户可选：`mysql`（默认，含 TDSQL 等 MySQL 兼容库）、`postgresql`（含 GaussDB PostgreSQL 兼容模式）、`gaussdb-oracle`（GaussDB Oracle 兼容） |
| Sheet 处理 | 每次只处理一个 Sheet；多 Sheet 文件通过下拉选择当前 Sheet |
| SQL 类型 | 默认生成批量 INSERT；可选同时生成 CREATE TABLE（中文名仅作表注释） |
| 空单元格 | 用户可选：空字符串（默认）或 `NULL` |
| 批量大小 | 默认 200 行/条，可调 1–1000 |
| 表头 | 自动推荐标题行；用户可改“跳过前 N 行 + 第 N+1 行为标题”，或无标题行 |
| 列名 | 标题去首尾空格、空白转 `_`、非法字符转 `_`、去重加 `_2`；空标题用 `column_N` |
| 类型推断 | `BIGINT` / `DECIMAL(p,s)` / `DATE` / `DATETIME` / `VARCHAR(n)` / `TEXT`，用户可逐列修改 |
| 文件格式 | `.xlsx`、`.xls`、`.csv` |
| 进度条 | 文件解析用不确定进度；SQL 生成按已处理行数分块让出主线程并更新百分比 |
| 文件下载 | UTF-8 带 BOM，`<表名>-<yyyyMMdd-HHmmss>.sql` |

### 方言差异

| 方言 | 标识符引用 | 字符串转义 | 批量 INSERT 形态 |
| --- | --- | --- | --- |
| MySQL | 反引号，内部反引号双写 | `''` 双写单引号，反斜杠按字面保留 | `INSERT INTO ... VALUES (...), (...);` |
| PostgreSQL | 双引号，内部双引号双写 | `''` 双写单引号 | 同上 |
| GaussDB（Oracle 兼容） | 双引号，内部双引号双写 | `''` 双写单引号，反斜杠按字面保留 | 日期输出 `DATE '...'`、日期时间输出 `TIMESTAMP '...'`；空字符串等价 `NULL`，空值固定输出 `NULL` |

### 类型推断规则

1. 忽略空值后无样本：`VARCHAR(255)`。
2. 全部匹配 `^-?\d+$`、无前导零（`0` 除外）、且绝对值不超过 `Number.MAX_SAFE_INTEGER`：`BIGINT`。
3. 全部匹配十进制数字且整数位 + 小数位 ≤ 65、小数位 ≤ 30：`DECIMAL(p,s)`，`p = 整数位数 + s`（至少 1）。
4. 全部匹配 `YYYY-MM-DD` 且为合法日期：`DATE`。
5. 全部匹配 `YYYY-MM-DD HH:mm[:ss]` 且合法：`DATETIME`。
6. 全部为文本且最大长度 ≤ 1024：`VARCHAR(max(64, 最大长度))`。
7. 其他（超长或混合类型）：`TEXT`。

---

### Task 1: 表格抽取与字段映射引擎

**Files:**
- Create: `web-stack-vue/src/utils/excelToSql.ts`
- Test: `web-stack-vue/src/utils/excelToSql.spec.ts`

**Interfaces:**
- Consumes: 无
- Produces:

```ts
export type SqlDialect = 'mysql' | 'postgresql' | 'gaussdb-oracle'
export type ColumnSqlType = 'BIGINT' | 'DECIMAL' | 'DATE' | 'DATETIME' | 'VARCHAR' | 'TEXT'
export type SourceCell = string | null
export interface SourceSheet { name: string; rows: SourceCell[][] }
export interface ExtractedTable { header: string[]; rows: SourceCell[][]; rowCount: number; skippedBlankRows: number }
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
export function detectHeaderRow(sheet: SourceSheet): number
export function extractTableData(sheet: SourceSheet, headerRowIndex: number): ExtractedTable
export function normalizeColumnName(header: string, fallbackIndex: number): string
export function inferColumnType(values: SourceCell[]): Pick<ColumnMapping, 'type' | 'maxLength' | 'precision' | 'scale'>
export function buildColumnMappings(header: string[], rows: SourceCell[][]): ColumnMapping[]
```

- [ ] **Step 1: 写失败测试**：覆盖表头前有标题行、无标题行（`headerRowIndex = -1`）、全空行跳过、尾部空行不计入 `rowCount`、`00123` 不推断为整数、长数字推断为 `TEXT`、日期/日期时间识别、混合类型降级 `TEXT`、重复列名加 `_2`、非法字符与数字开头列名规范化。
- [ ] **Step 2: 运行 `npm run test -- src/utils/excelToSql.spec.ts` 确认失败**。
- [ ] **Step 3: 实现上述导出函数**；`extractTableData` 以 `headerRowIndex` 行为表头，无标题行时生成 `column_1..N`，数据区按列数补齐，忽略所有单元格均为空或纯空白的行。
- [ ] **Step 4: 运行单测确认通过**。
- [ ] **Step 5: 提交** `Excel 转 SQL：新增表格抽取与字段映射引擎`。

### Task 2: 方言转义与批量 INSERT 生成

**Files:**
- Modify: `web-stack-vue/src/utils/excelToSql.ts`
- Test: `web-stack-vue/src/utils/excelToSql.spec.ts`

**Interfaces:**

```ts
export interface SqlGenerateOptions {
  dialect: SqlDialect
  tableName: string
  nullForEmpty: boolean
  batchSize: number
  columns: ColumnMapping[]
}
export function escapeSqlIdentifier(name: string, dialect: SqlDialect): string
export function escapeSqlString(value: string, dialect: SqlDialect): string
export function normalizeTableName(raw: string): string
export function generateInsertStatements(options: SqlGenerateOptions, rows: SourceCell[][]): string[]
export function buildSqlFile(statements: string[]): string
export function buildSqlPreview(options: SqlGenerateOptions, rows: SourceCell[][], maxRows: number): string
```

- [ ] **Step 1: 写失败测试**：三种方言的标识符引用与内部引号双写；字符串单引号/反斜杠/换行/Emoji；空值默认空串与可选 `NULL`；被排除列不进入 SQL；批量大小 1 与 200 的语句数量；GaussDB Oracle 兼容模式的 `DATE`/`TIMESTAMP` 字面量与空值固定 `NULL`；预览只取前 N 行但语句结构与全量一致；表名规范化与非法表名拒绝。
- [ ] **Step 2: 运行单测确认失败**。
- [ ] **Step 3: 实现转义与生成函数**；值为空时按 `nullForEmpty` 输出 `NULL` 或 `''`；非空值一律按文本字面量输出（数值列也使用引号，避免精度/前导零问题）；列值为 `null` 且列类型非文本时同样走空值策略。
- [ ] **Step 4: 运行单测确认通过**。
- [ ] **Step 5: 提交** `Excel 转 SQL：支持多方言 INSERT 生成`。

### Task 3: 文件解析层

**Files:**
- Create: `web-stack-vue/src/utils/excelFile.ts`
- Test: `web-stack-vue/src/utils/excelFile.spec.ts`

**Interfaces:**

```ts
export interface ParsedWorkbook { fileName: string; sheets: SourceSheet[]; warnings: string[] }
export const MAX_FILE_BYTES = 20 * 1024 * 1024
export const ROW_WARN_LIMIT = 50_000
export const ROW_HARD_LIMIT = 200_000
export function detectCsvDelimiter(text: string): ',' | ';' | '\t'
export function decodeCsvBytes(bytes: ArrayBuffer): string
export function matrixFromCsvText(text: string): SourceCell[][]
export async function parseWorkbookFile(file: File): Promise<ParsedWorkbook>
```

- [ ] **Step 1: 写失败测试**：UTF-8 BOM、GBK/GB18030 字节解码、分隔符自动识别、带引号逗号与引号内换行、空单元格转 `null`、空文件/不支持扩展名/超 20MB 报错、用 SheetJS 现场构造的工作簿验证 Sheet 列表与日期/长数字单元格的文本保真。
- [ ] **Step 2: 运行单测确认失败**。
- [ ] **Step 3: 实现解析层**：CSV 先按 BOM 与严格 UTF-8 解码，失败回退 `gb18030`，再用 SheetJS 解析；Excel 动态 `import('xlsx')`，使用 `cell.w` 优先获取显示文本，日期单元格规范化为 `YYYY-MM-DD` / `YYYY-MM-DD HH:mm:ss`，不安全的数值型大整数给出 warning。
- [ ] **Step 4: 运行单测确认通过**。
- [ ] **Step 5: 提交** `Excel 转 SQL：新增 Excel/CSV 本地解析层`。

### Task 4: 页面组件与独立页面

**Files:**
- Create: `web-stack-vue/src/components/excel-sql/RawDataPreview.vue`
- Create: `web-stack-vue/src/components/excel-sql/ColumnMappingTable.vue`
- Create: `web-stack-vue/src/views/ExcelToSql.vue`
- Modify: `web-stack-vue/src/router/index.ts`
- Modify: `web-stack-vue/src/components/Layout/Sidebar.vue`

**Interfaces:**
- `RawDataPreview`：props `rows: SourceCell[][]`、`headerRowIndex: number`、`limit?: number`。
- `ColumnMappingTable`：props `modelValue: ColumnMapping[]`、`sampleRows: SourceCell[][]`；emits `update:modelValue`。
- 页面消费 Task 1–3 的全部导出；方言、空值策略、批量大小、表名、表头行、映射变更后实时重算摘要与预览。

- [ ] **Step 1: 使用 `ui-ux-pro-max` 的既有 stack 风格与进度/错误无障碍建议实现组件**；沿用 `JsonToExcel.vue` 的 `tool-page` / 两栏 workspace / `action-bar` 视觉语言，不引入新样式体系。
- [ ] **Step 2: 实现上传与解析**：拖拽/点击选择文件，解析中显示不确定进度，失败用 `role="alert"` 文案；成功后默认选第一个 Sheet，自动推荐表头行并生成映射。
- [ ] **Step 3: 实现配置区**：Sheet 下拉、表头行选择（含无标题行）、方言、表名、空值策略（默认空字符串）、批量大小、字段映射表（勾选、目标字段名、类型、样本值）。
- [ ] **Step 4: 实现摘要与 SQL 预览**：显示有效记录数、忽略空行数、字段数、预计 INSERT 条数；预览前 50 行；校验失败（空表名、无勾选列、无有效数据、超硬上限）时禁用导出并给出原因。
- [ ] **Step 5: 实现导出与进度条**：按批生成语句并每批让出主线程（`setTimeout(0)`），进度条显示已处理行数百分比；完成后用 `Blob` + UTF-8 BOM 下载，导出期间禁用重复点击；取消/换文件时重置状态。
- [ ] **Step 6: 接入路由与侧边栏**：新增公开菜单项“Excel 转 SQL”，不设置登录锁，不影响其他入口。
- [ ] **Step 7: 运行 `npm run test`、`npm run type-check`、`npm run build` 全部通过**。
- [ ] **Step 8: 提交** `Excel 转 SQL：新增独立页面与入口`。

### Task 5: 最终验收

- [ ] 用生成的含中文、引号、换行、空值、长数字、前导零、日期、空行的样例分别验证 CSV（UTF-8 与 GBK）与 XLSX。
- [ ] 核对三种方言输出：标识符引用、字符串转义、空值策略、批量大小、INSERT 条数与有效记录数一致。
- [ ] 核对表头前有说明行、尾部空行、无标题行、排除列、多 Sheet 切换后的预览与导出结果。
- [ ] 验证空文件、损坏文件、超 20MB、超硬上限时不会生成半截文件。
- [ ] 运行 `npm run test`、`npm run type-check`、`npm run build` 并记录结果。

