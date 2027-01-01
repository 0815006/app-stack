<template>
  <div class="tool-page json-sql-page">
    <header class="tool-hero">
      <div>
        <span class="tool-eyebrow">LOCAL DATA EXPORT</span>
        <h1 class="tool-title">JSON 转 SQL</h1>
        <p class="tool-description">
          粘贴或上传 JSON / JSONL，自动铺平对象字段，按数据库方言生成批量 INSERT 与可选建表语句。全部在浏览器本地处理。
        </p>
      </div>
      <span class="tool-meta">本地处理 · 数据不上传</span>
    </header>

    <div class="json-sql-workspace">
      <section class="tool-panel json-input-panel" aria-label="JSON 输入">
        <div class="tool-panel-header">
          <h2 class="tool-panel-title">
            <el-icon aria-hidden="true"><EditPen /></el-icon>
            JSON / JSONL 输入
          </h2>
          <div class="tool-actions">
            <el-button text type="primary" size="small" @click="fillExample">
              <el-icon aria-hidden="true"><MagicStick /></el-icon>
              示例
            </el-button>
            <el-button text size="small" @click="openFilePicker">
              <el-icon aria-hidden="true"><UploadFilled /></el-icon>
              选择文件
            </el-button>
            <el-button type="primary" size="small" :disabled="!inputText.trim() || parsing" :loading="parsing" @click="parseInput">
              解析预览
            </el-button>
            <el-button text size="small" @click="clearAll">
              <el-icon aria-hidden="true"><Delete /></el-icon>
              清空
            </el-button>
            <input ref="fileInput" class="file-input" type="file" accept=".json,.jsonl,.ndjson" @change="onFileInputChange" />
          </div>
        </div>
        <div class="tool-panel-body input-body">
          <el-input
            v-model="inputText"
            type="textarea"
            :rows="10"
            resize="vertical"
            aria-label="待转换的 JSON 或 JSONL"
            placeholder="粘贴 JSON 对象数组、单个 JSON 对象，或每行一条记录的 JSONL…"
            @input="handleInputChange"
          />
          <div class="parse-status" aria-live="polite">
            <span v-if="parseError" class="status-error">
              <el-icon aria-hidden="true"><CircleClose /></el-icon>
              {{ parseError }}
            </span>
            <span v-else-if="stale" class="status-stale">
              <el-icon aria-hidden="true"><WarningFilled /></el-icon>
              输入已变更，请重新点击“解析预览”
            </span>
            <span v-else-if="table" class="status-ok">
              <el-icon aria-hidden="true"><CircleCheck /></el-icon>
              已识别 {{ table.recordCount }} 条记录 · {{ table.headers.length }} 个字段
            </span>
            <span v-else class="status-idle">
              <el-icon aria-hidden="true"><InfoFilled /></el-icon>
              支持对象数组、单对象和 JSONL；嵌套对象自动铺平为点路径
            </span>
          </div>
        </div>
      </section>

      <template v-if="table && extracted">
        <section class="tool-panel" aria-label="转换配置">
          <div class="tool-panel-header">
            <h2 class="tool-panel-title">
              <el-icon aria-hidden="true"><Setting /></el-icon>
              转换配置
            </h2>
          </div>
          <div class="tool-panel-body input-body">
            <div class="config-grid">
              <label class="config-item">
                <span>数据库方言</span>
                <el-select v-model="dialect" aria-label="选择数据库方言">
                  <el-option label="MySQL 8.4" value="mysql" />
                  <el-option label="PostgreSQL" value="postgresql" />
                  <el-option label="GaussDB（Oracle 兼容）" value="gaussdb-oracle" />
                </el-select>
                <em>{{ dialectHint }}</em>
              </label>

              <label class="config-item">
                <span>目标表名</span>
                <el-input v-model="tableName" aria-label="目标表名" placeholder="例如 data_table" />
                <em v-if="tableName.trim() && normalizedTableName !== tableName.trim()">
                  将使用规范化表名：{{ normalizedTableName || '（无效）' }}
                </em>
              </label>

              <label class="config-item">
                <span>空单元格处理</span>
                <el-select v-model="emptyMode" aria-label="空单元格处理方式">
                  <el-option label="空字符串 ''（默认）" value="empty" :disabled="isOracleCompatible" />
                  <el-option label="NULL" value="null" />
                </el-select>
                <em v-if="isOracleCompatible">Oracle 兼容模式下 '' 等价于 NULL，空单元格固定输出 NULL</em>
              </label>

              <label class="config-item">
                <span>每条 INSERT 行数</span>
                <el-input-number v-model="batchSize" :min="1" :max="1000" :step="50" step-strictly aria-label="每条 INSERT 行数" />
                <em>{{ isOracleCompatible ? '部分 GaussDB 版本对多行 VALUES 有限制，可调小批量' : '范围 1–1000，默认 200' }}</em>
              </label>
            </div>

            <div class="ddl-options">
              <el-checkbox v-model="includeCreateTable">同时生成 CREATE TABLE</el-checkbox>
              <el-input
                v-model="tableComment"
                class="table-comment-input"
                :disabled="!includeCreateTable"
                maxlength="200"
                show-word-limit
                aria-label="表中文名"
                placeholder="表中文名（可选，仅作为表注释）"
              />
              <em>建表语句仅包含 CREATE TABLE 与注释，不生成 DROP / TRUNCATE</em>
            </div>

            <RawDataPreview :rows="previewRows" :header-row-index="0" :limit="8" />

            <div class="mapping-section">
              <div class="section-heading">
                <span>字段映射</span>
                <em>{{ includedCount }}/{{ mappings.length }} 个字段纳入导出</em>
              </div>
              <ColumnMappingTable v-model="mappings" :sample-rows="extracted.rows" />
            </div>
          </div>
        </section>

        <section id="sql-preview" class="tool-panel sql-preview-panel" aria-label="SQL 预览">
          <div class="tool-panel-header">
            <h2 class="tool-panel-title">
              <el-icon aria-hidden="true"><DataAnalysis /></el-icon>
              SQL 预览
            </h2>
            <div class="preview-head-actions">
              <span class="preview-dialect">{{ dialectLabel }}</span>
              <el-button text size="small" :disabled="!previewText" @click="copyPreview">
                <el-icon aria-hidden="true"><CopyDocument /></el-icon>
                复制预览
              </el-button>
            </div>
          </div>
          <div class="output-content">
            <div class="stat-row">
              <el-tag type="primary">有效记录 {{ extracted.rowCount }} 行</el-tag>
              <el-tag type="success">{{ includedCount }}/{{ mappings.length }} 个字段</el-tag>
              <el-tag type="warning">预计 {{ statementCount }} 条 INSERT</el-tag>
              <el-tag v-if="includeCreateTable" type="success">含 CREATE TABLE</el-tag>
            </div>
            <el-alert v-for="(warning, index) in warnings" :key="index" :title="warning" type="warning" :closable="false" show-icon class="warning-item" />
            <el-alert v-if="validationError" :title="validationError" type="error" :closable="false" show-icon role="alert" class="warning-item" />
            <pre v-if="previewText" class="sql-preview" aria-label="SQL 预览内容">{{ previewText }}</pre>
            <div v-if="previewText" class="preview-foot">
              预览最多展示前 50 行，导出文件包含全部 {{ extracted.rowCount }} 行有效记录。
            </div>
          </div>
        </section>
      </template>
    </div>

    <div class="action-bar">
      <el-input v-model="fileName" aria-label="导出文件名" placeholder="导出文件名" class="file-name-input">
        <template #prefix><el-icon aria-hidden="true"><Document /></el-icon></template>
      </el-input>
      <el-button type="primary" :disabled="Boolean(validationError) || generating || parsing || !extracted" :loading="generating" @click="exportSql">
        <el-icon v-if="!generating" aria-hidden="true"><Download /></el-icon>
        生成并下载 .sql
      </el-button>
      <div v-if="generating || progress > 0" class="progress-box" aria-live="polite">
        <el-progress :percentage="progress" :stroke-width="8" />
        <span>{{ progressText }}</span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import {
  CircleCheck,
  CircleClose,
  CopyDocument,
  DataAnalysis,
  Delete,
  Document,
  Download,
  EditPen,
  InfoFilled,
  MagicStick,
  Setting,
  UploadFilled,
  WarningFilled,
} from '@element-plus/icons-vue'
import ColumnMappingTable from '@/components/excel-sql/ColumnMappingTable.vue'
import RawDataPreview from '@/components/excel-sql/RawDataPreview.vue'
import { ROW_HARD_LIMIT, ROW_WARN_LIMIT } from '@/utils/excelFile'
import copyToClipboard from '@/utils/clipboard'
import {
  buildColumnMappings,
  buildCreateTableStatements,
  buildSqlFile,
  buildSqlPreview,
  extractTableData,
  generateInsertStatements,
  normalizeTableName,
} from '@/utils/excelToSql'
import type { ColumnMapping, ExtractedTable, SqlDialect, SqlGenerateOptions } from '@/utils/excelToSql'
import { parseJsonRecords, recordsToTable } from '@/utils/jsonToTable'
import type { JsonTable } from '@/utils/jsonToTable'

const previewRowLimit = 50
const fileInput = ref<HTMLInputElement | null>(null)
const inputText = ref('')
const parsing = ref(false)
const parseError = ref('')
const stale = ref(false)
const table = ref<JsonTable | null>(null)
const extracted = ref<ExtractedTable | null>(null)
const mappings = ref<ColumnMapping[]>([])
const dialect = ref<SqlDialect>('mysql')
const tableName = ref('data_table')
const emptyMode = ref<'empty' | 'null'>('empty')
const batchSize = ref(200)
const includeCreateTable = ref(false)
const tableComment = ref('')
const fileName = ref('data.sql')
const generating = ref(false)
const progress = ref(0)
const progressText = ref('')

const normalizedTableName = computed(() => normalizeTableName(tableName.value))
const includedColumns = computed(() => mappings.value.filter((column) => column.include && column.targetName.trim() !== ''))
const includedCount = computed(() => includedColumns.value.length)
const isOracleCompatible = computed(() => dialect.value === 'gaussdb-oracle')
const dialectLabel = computed(() => ({
  mysql: 'MySQL 8.4',
  postgresql: 'PostgreSQL',
  'gaussdb-oracle': 'GaussDB（Oracle 兼容）',
})[dialect.value])
const dialectHint = computed(() => {
  if (dialect.value === 'mysql') return 'MySQL 兼容数据库（含 TDSQL）通用'
  if (dialect.value === 'postgresql') return '同时覆盖 GaussDB PostgreSQL 兼容模式'
  return '请按目标库实际存储的大小写填写表名和字段名；未加引号创建的 Oracle 对象通常为大写'
})
const previewRows = computed(() => (table.value ? [table.value.headers, ...table.value.rows] : []))
const statementCount = computed(() => {
  if (!extracted.value || !extracted.value.rowCount) return 0
  const size = Math.max(1, Math.min(1000, batchSize.value || 200))
  return Math.ceil(extracted.value.rowCount / size)
})

watch(dialect, (value) => {
  if (value === 'gaussdb-oracle') emptyMode.value = 'null'
})

const warnings = computed(() => {
  const list: string[] = []
  if (extracted.value && extracted.value.rowCount > ROW_WARN_LIMIT) {
    list.push(`有效记录超过 ${ROW_WARN_LIMIT} 行，生成与下载可能耗时较长`)
  }
  return list
})

const validationError = computed(() => {
  if (parsing.value) return ''
  if (!extracted.value) return '请先粘贴或上传 JSON 并解析预览'
  if (stale.value) return '输入已变更，请重新点击“解析预览”'
  if (extracted.value.rowCount === 0) return '没有可插入的数据行'
  if (extracted.value.rowCount > ROW_HARD_LIMIT) return `有效记录超过 ${ROW_HARD_LIMIT} 行上限，请拆分数据后再转换`
  if (!normalizedTableName.value) return '请填写有效的目标表名'
  if (!includedColumns.value.length) return '请至少勾选一个导出字段'
  if (mappings.value.some((column) => column.include && !column.targetName.trim())) return '目标字段名不能为空'
  const names = includedColumns.value.map((column) => column.targetName.trim().toLowerCase())
  if (new Set(names).size !== names.length) return '目标字段名不能重复'
  if (includeCreateTable.value) {
    if (tableComment.value.trim().length > 200) return '表中文名不能超过 200 个字符'
    for (const column of includedColumns.value) {
      const name = column.targetName.trim()
      if (column.type === 'VARCHAR') {
        const length = column.maxLength || 255
        if (!Number.isInteger(length) || length < 1 || length > 65535) return `字段「${name}」的 VARCHAR 长度必须为 1–65535 的整数`
      }
      if (column.type === 'DECIMAL') {
        const precision = column.precision ?? 18
        const scale = column.scale ?? 2
        if (!Number.isInteger(precision) || precision < 1 || precision > 65) return `字段「${name}」的 DECIMAL 精度必须为 1–65 的整数`
        if (!Number.isInteger(scale) || scale < 0 || scale > 30 || scale > precision) return `字段「${name}」的小数位必须为 0–30 且不能大于精度`
      }
    }
  }
  return ''
})

function buildOptions(): SqlGenerateOptions {
  return {
    dialect: dialect.value,
    tableName: tableName.value,
    nullForEmpty: emptyMode.value === 'null',
    batchSize: batchSize.value,
    columns: mappings.value,
    includeCreateTable: includeCreateTable.value,
    tableComment: tableComment.value.trim(),
  }
}

const previewText = computed(() => {
  if (validationError.value || !extracted.value) return ''
  try {
    return buildSqlPreview(buildOptions(), extracted.value.rows, previewRowLimit)
  } catch {
    return ''
  }
})

function handleInputChange(): void {
  stale.value = Boolean(table.value)
  parseError.value = ''
}

function openFilePicker(): void {
  if (parsing.value || generating.value) return
  fileInput.value?.click()
}

function onFileInputChange(event: Event): void {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  file.text().then((text) => {
    inputText.value = text
    void parseInput()
  }).catch(() => {
    parseError.value = '文件读取失败'
  })
}

function fillExample(): void {
  inputText.value = JSON.stringify([
    { id: 1, name: '张三', profile: { city: '北京' }, tags: ['a', 'b'] },
    { id: 2, name: '李四', profile: { city: '上海' }, tags: [] },
  ], null, 2)
  void parseInput()
}

async function parseInput(): Promise<void> {
  parseError.value = ''
  stale.value = false
  parsing.value = true
  await new Promise((resolve) => setTimeout(resolve, 0))
  try {
    const records = parseJsonRecords(inputText.value)
    const parsedTable = recordsToTable(records)
    if (!parsedTable.headers.length) throw new Error('没有识别到可导出的字段')
    table.value = parsedTable
    const tableData = extractTableData({ name: 'json', rows: [parsedTable.headers, ...parsedTable.rows] }, 0)
    extracted.value = tableData
    mappings.value = buildColumnMappings(parsedTable.headers, parsedTable.rows)
    progress.value = 0
    progressText.value = ''
    if (!tableName.value.trim() || tableName.value === 'data_table') tableName.value = 'data_table'
    if (!fileName.value.trim()) fileName.value = 'data.sql'
  } catch (error) {
    table.value = null
    extracted.value = null
    mappings.value = []
    parseError.value = error instanceof Error ? error.message : 'JSON 解析失败'
    ElMessage.error(parseError.value)
  } finally {
    parsing.value = false
  }
}

function clearAll(): void {
  inputText.value = ''
  parseError.value = ''
  stale.value = false
  table.value = null
  extracted.value = null
  mappings.value = []
  tableName.value = 'data_table'
  fileName.value = 'data.sql'
  dialect.value = 'mysql'
  emptyMode.value = 'empty'
  batchSize.value = 200
  includeCreateTable.value = false
  tableComment.value = ''
  progress.value = 0
  progressText.value = ''
}

function pad2(value: number): string {
  return value < 10 ? `0${value}` : String(value)
}

function buildDownloadName(): string {
  const raw = fileName.value.trim().replace(/[\\/:*?"<>|]/g, '').trim() || normalizedTableName.value || 'export'
  const base = raw.toLowerCase().endsWith('.sql') ? raw.slice(0, -4) : raw
  const now = new Date()
  const stamp = `${now.getFullYear()}${pad2(now.getMonth() + 1)}${pad2(now.getDate())}-${pad2(now.getHours())}${pad2(now.getMinutes())}${pad2(now.getSeconds())}`
  return `${base}-${stamp}.sql`
}

function yieldToBrowser(): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, 0))
}

async function copyPreview(): Promise<void> {
  if (!previewText.value) return
  try {
    await copyToClipboard(previewText.value)
    const copied = Math.min(extracted.value?.rowCount ?? 0, previewRowLimit)
    ElMessage.success(`已复制预览内容（前 ${copied} 行）`)
  } catch {
    ElMessage.error('复制失败，请检查浏览器剪贴板权限')
  }
}

function downloadText(text: string, name: string): void {
  const blob = new Blob([text], { type: 'text/plain;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = name
  document.body.appendChild(anchor)
  anchor.click()
  anchor.remove()
  URL.revokeObjectURL(url)
}

async function exportSql(): Promise<void> {
  if (validationError.value || !extracted.value || generating.value) return
  generating.value = true
  progress.value = 0
  progressText.value = '准备生成 SQL…'
  const rows = extracted.value.rows
  const options = buildOptions()
  const size = Math.max(1, Math.min(1000, options.batchSize || 200))
  const statements: string[] = []
  let insertCount = 0
  try {
    if (options.includeCreateTable) {
      progressText.value = '正在生成建表语句…'
      statements.push(...buildCreateTableStatements(options))
      await yieldToBrowser()
    }
    for (let start = 0; start < rows.length; start += size) {
      const chunk = rows.slice(start, start + size)
      const chunkStatements = generateInsertStatements(options, chunk)
      statements.push(...chunkStatements)
      insertCount += chunkStatements.length
      const processed = Math.min(rows.length, start + chunk.length)
      progress.value = Math.round((processed / rows.length) * 100)
      progressText.value = `正在生成 SQL：${processed} / ${rows.length} 行`
      await yieldToBrowser()
    }
    progressText.value = '正在整理并下载文件…'
    await yieldToBrowser()
    downloadText(buildSqlFile(statements), buildDownloadName())
    progress.value = 100
    progressText.value = `已生成 ${insertCount} 条 INSERT，共 ${rows.length} 行${options.includeCreateTable ? '（含建表语句）' : ''}`
    ElMessage.success(`已下载 SQL 文件（${insertCount} 条 INSERT${options.includeCreateTable ? ' + 建表语句' : ''}）`)
  } catch (error) {
    const message = error instanceof Error ? error.message : 'SQL 生成失败'
    parseError.value = message
    ElMessage.error(message)
  } finally {
    generating.value = false
  }
}
</script>

<style scoped>
.json-sql-workspace { display: flex; flex-direction: column; gap: 16px; }
.json-input-panel { min-height: auto; }
.sql-preview-panel { min-height: auto; }
.input-body { gap: 12px; }
.input-body :deep(.el-textarea__inner) { font-family: 'Cascadia Code', Consolas, Monaco, monospace; font-size: 12px; line-height: 1.6; }
.file-input { display: none; }
.parse-status { display: flex; min-height: 22px; color: #64748b; font-size: 12px; }
.parse-status > span { display: flex; align-items: flex-start; gap: 6px; }
.status-ok { color: var(--el-color-success); }
.status-error { color: var(--el-color-danger); }
.status-stale { color: var(--el-color-warning); }
.config-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; }
.config-item { display: flex; min-width: 0; flex-direction: column; gap: 5px; color: #334155; font-size: 12px; font-weight: 600; }
.config-item em { color: #64748b; font-size: 11px; font-style: normal; font-weight: 400; line-height: 1.5; }
.config-item :deep(.el-input-number), .config-item :deep(.el-select) { width: 100%; }
.ddl-options { display: flex; align-items: center; flex-wrap: wrap; gap: 8px 14px; padding: 10px 12px; border: 1px solid var(--color-border); border-radius: 10px; background: #f8fafc; }
.ddl-options em { color: #64748b; font-size: 12px; font-style: normal; }
.table-comment-input { width: 300px; }
.mapping-section { display: flex; flex-direction: column; gap: 8px; }
.section-heading { display: flex; align-items: center; justify-content: space-between; gap: 8px; color: #334155; font-size: 13px; font-weight: 700; }
.section-heading em { color: #64748b; font-size: 12px; font-style: normal; font-weight: 400; }
.preview-dialect { color: #64748b; font-size: 12px; }
.preview-head-actions { display: flex; align-items: center; gap: 8px; }
.output-content { padding: 14px 16px 16px; }
.stat-row { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 12px; }
.warning-item { margin-bottom: 8px; }
.sql-preview { margin: 0; padding: 14px; max-height: 480px; overflow: auto; border: 1px solid var(--color-border); border-radius: 10px; background: #0f172a; color: #e2e8f0; font-family: 'Cascadia Code', Consolas, Monaco, monospace; font-size: 12px; line-height: 1.7; white-space: pre; tab-size: 2; }
.preview-foot { margin-top: 8px; color: #64748b; font-size: 12px; }
.action-bar { position: sticky; bottom: 12px; z-index: 20; display: flex; align-items: center; flex-wrap: wrap; gap: 10px; margin-top: 16px; padding: 12px 14px; background: var(--color-card); border: 1px solid var(--color-border); border-radius: 12px; box-shadow: 0 -6px 20px rgba(15, 23, 42, 0.08); }
.file-name-input { width: 240px; }
.progress-box { display: flex; min-width: 220px; flex: 1; flex-direction: column; gap: 4px; color: #64748b; font-size: 12px; }
@media (max-width: 1100px) { .config-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 680px) { .config-grid { grid-template-columns: 1fr; } .file-name-input, .table-comment-input { width: 100%; } .progress-box { min-width: 100%; } }
</style>

