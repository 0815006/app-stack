<template>
  <div class="tool-page excel-json-page" :class="{ 'is-empty': !workbook && !parsing }">
    <header class="tool-hero">
      <div>
        <span class="tool-eyebrow">LOCAL DATA EXPORT</span>
        <h1 class="tool-title">Excel 转 JSON</h1>
        <p class="tool-description">
          上传 Excel 或 CSV，选择表头与字段映射，导出 JSON 数组或 JSONL。全部在浏览器本地处理，不上传数据。
        </p>
      </div>
      <span class="tool-meta">本地处理 · 数据不上传</span>
    </header>

    <div class="excel-json-workspace">
      <section class="tool-panel" aria-label="上传与配置">
        <div class="tool-panel-header">
          <h2 class="tool-panel-title">
            <el-icon aria-hidden="true"><UploadFilled /></el-icon>
            上传与配置
          </h2>
          <div class="tool-actions">
            <el-button text size="small" :disabled="(!workbook && !parsing) || exporting" @click="clearAll">
              <el-icon aria-hidden="true"><Delete /></el-icon>
              清空
            </el-button>
          </div>
        </div>

        <div class="tool-panel-body input-body">
          <div
            class="upload-zone"
            :class="{ 'is-dragging': dragActive, 'is-disabled': parsing, 'is-compact': Boolean(workbook) && !parsing }"
            role="button"
            tabindex="0"
            aria-label="选择或拖拽 Excel、CSV 文件"
            @click="openFilePicker"
            @keydown.enter.prevent="openFilePicker"
            @keydown.space.prevent="openFilePicker"
            @dragover.prevent="dragActive = true"
            @dragleave.prevent="dragActive = false"
            @drop.prevent="onDrop"
          >
            <el-icon class="upload-icon" aria-hidden="true"><UploadFilled /></el-icon>
            <p>{{ parsing ? '正在本地解析文件…' : workbook ? '点击或拖拽更换文件' : '点击选择，或把文件拖到这里' }}</p>
            <span>支持 .xlsx / .xls / .csv，单文件不超过 20MB，每次处理一个 Sheet</span>
            <input ref="fileInput" class="file-input" type="file" accept=".xlsx,.xls,.csv" @change="onFileInputChange" />
          </div>

          <el-progress v-if="parsing" :percentage="50" :indeterminate="true" :duration="1.5" :show-text="false" :stroke-width="6" aria-label="正在解析文件" />

          <el-alert v-if="parseError" :title="parseError" type="error" :closable="false" show-icon role="alert" />

          <template v-if="workbook && currentSheet">
            <div class="file-summary">
              <el-icon aria-hidden="true"><Document /></el-icon>
              <span class="file-name" :title="workbook.fileName">{{ workbook.fileName }}</span>
              <span class="file-meta">{{ workbook.sheets.length }} 个 Sheet · 当前 {{ currentSheet.rows.length }} 行原始数据</span>
            </div>

            <div class="config-grid">
              <label class="config-item">
                <span>工作表（每次只处理一个）</span>
                <el-select v-model="selectedSheetName" aria-label="选择工作表" @change="applySheet">
                  <el-option v-for="sheet in workbook.sheets" :key="sheet.name" :label="sheet.name" :value="sheet.name" />
                </el-select>
              </label>

              <label class="config-item">
                <span>表头所在行（0 表示无标题行）</span>
                <el-input-number v-model="headerLine" :min="0" :max="currentSheet.rows.length" :step="1" step-strictly aria-label="表头所在行" @change="refreshExtraction" />
                <em v-if="headerLine > 0">跳过前 {{ headerLine - 1 }} 行说明，第 {{ headerLine }} 行作为标题且不输出</em>
                <em v-else>不跳过任何行，字段名使用 column_1、column_2…</em>
              </label>

              <label class="config-item">
                <span>输出格式</span>
                <el-select v-model="format" aria-label="选择输出格式">
                  <el-option label="JSON 数组" value="json" />
                  <el-option label="JSON Lines（每行一条）" value="jsonl" />
                </el-select>
              </label>

              <label class="config-item">
                <span>空单元格处理</span>
                <el-select v-model="emptyMode" aria-label="空单元格处理方式">
                  <el-option label="省略字段（默认）" value="omit" />
                  <el-option label="输出 null" value="null" />
                </el-select>
              </label>
            </div>

            <RawDataPreview :rows="currentSheet.rows" :header-row-index="headerLine - 1" />

            <div class="mapping-section">
              <div class="section-heading">
                <span>字段映射</span>
                <em>{{ includedCount }}/{{ mappings.length }} 个字段纳入导出</em>
              </div>
              <ColumnMappingTable v-model="mappings" :sample-rows="extracted?.rows ?? []" :show-type="false" />
            </div>
          </template>
        </div>
      </section>

      <section class="tool-panel" aria-label="JSON 预览">
        <div class="tool-panel-header">
          <h2 class="tool-panel-title">
            <el-icon aria-hidden="true"><DataAnalysis /></el-icon>
            JSON 预览
          </h2>
          <div v-if="extracted" class="preview-head-actions">
            <span class="preview-format">{{ format === 'json' ? 'JSON 数组' : 'JSON Lines' }}</span>
            <el-button text size="small" :disabled="!previewText" @click="copyPreview">
              <el-icon aria-hidden="true"><CopyDocument /></el-icon>
              复制预览
            </el-button>
          </div>
        </div>
        <div class="output-content">
          <div v-if="!extracted" class="empty-state">
            <el-icon aria-hidden="true"><Document /></el-icon>
            <p>上传文件后在这里预览 JSON</p>
            <span>可输出标准 JSON 数组或每行一条记录的 JSONL。</span>
          </div>
          <template v-else>
            <div class="stat-row">
              <el-tag type="primary">有效记录 {{ extracted.rowCount }} 行</el-tag>
              <el-tag type="info">忽略空行 {{ extracted.skippedBlankRows }} 行</el-tag>
              <el-tag type="success">{{ includedCount }}/{{ mappings.length }} 个字段</el-tag>
            </div>
            <el-alert v-for="(warning, index) in warnings" :key="index" :title="warning" type="warning" :closable="false" show-icon class="warning-item" />
            <el-alert v-if="validationError" :title="validationError" type="error" :closable="false" show-icon role="alert" class="warning-item" />
            <pre v-if="previewText" class="json-preview" aria-label="JSON 预览内容">{{ previewText }}</pre>
            <div v-if="previewText" class="preview-foot">
              预览最多展示前 50 条，导出文件包含全部 {{ extracted.rowCount }} 条记录。
            </div>
          </template>
        </div>
      </section>
    </div>

    <div class="action-bar">
      <el-input v-model="fileName" aria-label="导出文件名" placeholder="导出文件名" class="file-name-input">
        <template #prefix><el-icon aria-hidden="true"><Document /></el-icon></template>
      </el-input>
      <el-button type="primary" :disabled="Boolean(validationError) || exporting || parsing || !extracted" :loading="exporting" @click="exportJson">
        <el-icon v-if="!exporting" aria-hidden="true"><Download /></el-icon>
        生成并下载
      </el-button>
      <div v-if="exporting || progress > 0" class="progress-box" aria-live="polite">
        <el-progress :percentage="progress" :stroke-width="8" />
        <span>{{ progressText }}</span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { CopyDocument, DataAnalysis, Delete, Document, Download, UploadFilled } from '@element-plus/icons-vue'
import ColumnMappingTable from '@/components/excel-sql/ColumnMappingTable.vue'
import RawDataPreview from '@/components/excel-sql/RawDataPreview.vue'
import { parseWorkbookFile, ROW_HARD_LIMIT, ROW_WARN_LIMIT } from '@/utils/excelFile'
import type { ParsedWorkbook } from '@/utils/excelFile'
import copyToClipboard from '@/utils/clipboard'
import { buildColumnMappings, detectHeaderRow, extractTableData } from '@/utils/excelToSql'
import type { ColumnMapping, ExtractedTable } from '@/utils/excelToSql'
import { buildJsonPreview, buildJsonRecords, buildJsonText } from '@/utils/excelToJson'
import type { JsonEmptyMode, JsonOutputFormat, JsonScalar } from '@/utils/excelToJson'

const previewLimit = 50
const chunkSize = 1000
const fileInput = ref<HTMLInputElement | null>(null)
const dragActive = ref(false)
const parsing = ref(false)
const parseError = ref('')
const workbook = ref<ParsedWorkbook | null>(null)
const selectedSheetName = ref('')
const headerLine = ref(1)
const format = ref<JsonOutputFormat>('json')
const emptyMode = ref<JsonEmptyMode>('omit')
const mappings = ref<ColumnMapping[]>([])
const extracted = ref<ExtractedTable | null>(null)
const fileName = ref('')
const exporting = ref(false)
const progress = ref(0)
const progressText = ref('')

const currentSheet = computed(() => workbook.value?.sheets.find((sheet) => sheet.name === selectedSheetName.value) ?? null)
const includedCount = computed(() => mappings.value.filter((item) => item.include && item.targetName.trim() !== '').length)

const validationError = computed(() => {
  if (parsing.value) return ''
  if (!workbook.value) return '请先上传 Excel 或 CSV 文件'
  if (!currentSheet.value) return '请选择工作表'
  if (!extracted.value) return ''
  if (extracted.value.rowCount === 0) return '当前表头设置下没有可导出的数据行'
  if (extracted.value.rowCount > ROW_HARD_LIMIT) return `有效记录超过 ${ROW_HARD_LIMIT} 行上限，请拆分文件后再转换`
  if (!includedCount.value) return '请至少勾选一个导出字段'
  if (mappings.value.some((item) => item.include && !item.targetName.trim())) return '目标字段名不能为空'
  const names = mappings.value.filter((item) => item.include).map((item) => item.targetName.trim())
  if (new Set(names).size !== names.length) return '目标字段名不能重复'
  return ''
})

const warnings = computed(() => {
  const list = [...(workbook.value?.warnings ?? [])]
  if (extracted.value && extracted.value.rowCount > ROW_WARN_LIMIT) {
    list.push(`有效记录超过 ${ROW_WARN_LIMIT} 行，导出可能耗时较长`)
  }
  return list
})

const previewText = computed(() => {
  if (validationError.value || !extracted.value) return ''
  const records = buildJsonRecords(extracted.value.rows.slice(0, previewLimit), {
    fields: mappings.value,
    emptyMode: emptyMode.value,
  })
  return buildJsonPreview(records, format.value, previewLimit)
})

function openFilePicker(): void {
  if (parsing.value || exporting.value) return
  fileInput.value?.click()
}

function onFileInputChange(event: Event): void {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (file) void handleFile(file)
}

function onDrop(event: DragEvent): void {
  dragActive.value = false
  if (parsing.value || exporting.value) return
  const file = event.dataTransfer?.files?.[0]
  if (file) void handleFile(file)
}

function resetParsedState(): void {
  workbook.value = null
  selectedSheetName.value = ''
  headerLine.value = 1
  extracted.value = null
  mappings.value = []
  parseError.value = ''
  progress.value = 0
  progressText.value = ''
}

async function handleFile(file: File): Promise<void> {
  if (exporting.value) return
  resetParsedState()
  fileName.value = ''
  parsing.value = true
  try {
    const parsed = await parseWorkbookFile(file)
    if (!parsed.sheets.length) throw new Error('文件中没有可读取的 Sheet')
    workbook.value = parsed
    const baseName = file.name.replace(/\.[^.]+$/, '') || 'export'
    fileName.value = `${baseName}.json`
    selectedSheetName.value = parsed.sheets[0].name
    applySheet()
    ElMessage.success(`已解析 ${parsed.fileName}`)
  } catch (error) {
    parseError.value = error instanceof Error ? error.message : '文件解析失败'
    ElMessage.error(parseError.value)
  } finally {
    parsing.value = false
  }
}

function applySheet(): void {
  const sheet = currentSheet.value
  if (!sheet) {
    extracted.value = null
    mappings.value = []
    return
  }
  const detected = detectHeaderRow(sheet)
  headerLine.value = detected >= 0 ? detected + 1 : 0
  refreshExtraction()
}

function refreshExtraction(): void {
  const sheet = currentSheet.value
  if (!sheet) return
  const table = extractTableData(sheet, headerLine.value - 1)
  extracted.value = table
  mappings.value = buildColumnMappings(table.header, table.rows)
  progress.value = 0
  progressText.value = ''
}

function clearAll(): void {
  resetParsedState()
  format.value = 'json'
  emptyMode.value = 'omit'
  fileName.value = ''
}

function pad2(value: number): string {
  return value < 10 ? `0${value}` : String(value)
}

function buildDownloadName(): string {
  const raw = fileName.value.trim().replace(/[\\/:*?"<>|]/g, '').trim() || 'export'
  const extension = format.value === 'jsonl' ? '.jsonl' : '.json'
  const base = /\.(json|jsonl)$/i.test(raw) ? raw.replace(/\.(json|jsonl)$/i, '') : raw
  const now = new Date()
  const stamp = `${now.getFullYear()}${pad2(now.getMonth() + 1)}${pad2(now.getDate())}-${pad2(now.getHours())}${pad2(now.getMinutes())}${pad2(now.getSeconds())}`
  return `${base}-${stamp}${extension}`
}

function yieldToBrowser(): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, 0))
}

async function copyPreview(): Promise<void> {
  if (!previewText.value) return
  try {
    await copyToClipboard(previewText.value)
    const copied = Math.min(extracted.value?.rowCount ?? 0, previewLimit)
    ElMessage.success(`已复制预览内容（前 ${copied} 条记录）`)
  } catch {
    ElMessage.error('复制失败，请检查浏览器剪贴板权限')
  }
}

function downloadText(text: string, name: string): void {
  const blob = new Blob([text], { type: 'application/json;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = name
  document.body.appendChild(anchor)
  anchor.click()
  anchor.remove()
  URL.revokeObjectURL(url)
}

async function exportJson(): Promise<void> {
  if (validationError.value || !extracted.value || exporting.value) return
  exporting.value = true
  progress.value = 0
  progressText.value = '准备生成 JSON…'
  const rows = extracted.value.rows
  const records: Record<string, JsonScalar>[] = []
  try {
    for (let start = 0; start < rows.length; start += chunkSize) {
      const chunk = rows.slice(start, start + chunkSize)
      records.push(...buildJsonRecords(chunk, { fields: mappings.value, emptyMode: emptyMode.value }))
      const processed = Math.min(rows.length, start + chunk.length)
      progress.value = Math.round((processed / rows.length) * 100)
      progressText.value = `正在生成 JSON：${processed} / ${rows.length} 行`
      await yieldToBrowser()
    }
    progressText.value = '正在整理并下载文件…'
    await yieldToBrowser()
    downloadText(buildJsonText(records, format.value), buildDownloadName())
    progress.value = 100
    progressText.value = `已生成 ${records.length} 条记录（${format.value === 'jsonl' ? 'JSONL' : 'JSON'}）`
    ElMessage.success(`已下载 JSON 文件（${records.length} 条记录）`)
  } catch (error) {
    const message = error instanceof Error ? error.message : 'JSON 生成失败'
    parseError.value = message
    ElMessage.error(message)
  } finally {
    exporting.value = false
  }
}
</script>

<style scoped>
.excel-json-workspace { display: flex; flex-direction: column; gap: 16px; }
.input-body { gap: 14px; }
.upload-zone { display: flex; flex-direction: column; align-items: center; gap: 6px; padding: 22px 16px; border: 1px dashed #94a3b8; border-radius: 12px; background: #f8fafc; color: #475569; text-align: center; cursor: pointer; transition: border-color 0.15s, background-color 0.15s; }
.upload-zone:hover, .upload-zone:focus-visible, .upload-zone.is-dragging { border-color: var(--el-color-primary); background: #eff6ff; outline: none; }
.upload-zone.is-disabled { cursor: wait; opacity: 0.7; }
.upload-zone p { margin: 0; color: #1e293b; font-weight: 700; }
.upload-zone span { color: #64748b; font-size: 12px; }
.upload-icon { color: var(--el-color-primary); font-size: 30px; }
.file-input { display: none; }
.upload-zone.is-compact { flex-direction: row; justify-content: flex-start; gap: 10px; padding: 10px 14px; text-align: left; }
.upload-zone.is-compact .upload-icon { font-size: 20px; }
.upload-zone.is-compact span { display: none; }

.excel-json-page.is-empty .excel-json-workspace { gap: 12px; }
.excel-json-page.is-empty .tool-panel { min-height: auto; }
.excel-json-page.is-empty .upload-zone { min-height: 220px; justify-content: center; padding: 36px 24px; }
.excel-json-page.is-empty .upload-zone p { font-size: 15px; }
.excel-json-page.is-empty .upload-icon { font-size: 38px; }
.excel-json-page.is-empty .output-content { padding: 0; }
.excel-json-page.is-empty .empty-state { min-height: 190px; padding: 20px 16px; }
.file-summary { display: flex; align-items: center; gap: 8px; min-width: 0; padding: 8px 10px; border: 1px solid var(--color-border); border-radius: 10px; background: #f8fafc; color: #475569; font-size: 12px; }
.file-name { overflow: hidden; color: #1e293b; font-weight: 700; text-overflow: ellipsis; white-space: nowrap; }
.file-meta { margin-left: auto; flex: 0 0 auto; color: #64748b; }
.config-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; }
.config-item { display: flex; min-width: 0; flex-direction: column; gap: 5px; color: #334155; font-size: 12px; font-weight: 600; }
.config-item em { color: #64748b; font-size: 11px; font-style: normal; font-weight: 400; line-height: 1.5; }
.config-item :deep(.el-input-number), .config-item :deep(.el-select) { width: 100%; }
.mapping-section { display: flex; flex-direction: column; gap: 8px; }
.section-heading { display: flex; align-items: center; justify-content: space-between; gap: 8px; color: #334155; font-size: 13px; font-weight: 700; }
.section-heading em { color: #64748b; font-size: 12px; font-style: normal; font-weight: 400; }
.preview-format { color: #64748b; font-size: 12px; }
.preview-head-actions { display: flex; align-items: center; gap: 8px; }
.output-content { padding: 14px 16px 16px; }
.empty-state { display: flex; min-height: 200px; flex-direction: column; align-items: center; justify-content: center; gap: 8px; color: #94a3b8; text-align: center; }
.empty-state .el-icon { font-size: 42px; }
.empty-state p { margin: 0; color: #475569; font-weight: 700; }
.empty-state span { max-width: 360px; font-size: 13px; line-height: 1.6; }
.stat-row { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 12px; }
.warning-item { margin-bottom: 8px; }
.json-preview { margin: 0; padding: 14px; max-height: 480px; overflow: auto; border: 1px solid var(--color-border); border-radius: 10px; background: #0f172a; color: #e2e8f0; font-family: 'Cascadia Code', Consolas, Monaco, monospace; font-size: 12px; line-height: 1.7; white-space: pre; tab-size: 2; }
.preview-foot { margin-top: 8px; color: #64748b; font-size: 12px; }
.action-bar { position: sticky; bottom: 12px; z-index: 20; display: flex; align-items: center; flex-wrap: wrap; gap: 10px; margin-top: 16px; padding: 12px 14px; background: var(--color-card); border: 1px solid var(--color-border); border-radius: 12px; box-shadow: 0 -6px 20px rgba(15, 23, 42, 0.08); }
.file-name-input { width: 240px; }
.progress-box { display: flex; min-width: 220px; flex: 1; flex-direction: column; gap: 4px; color: #64748b; font-size: 12px; }
@media (max-width: 1100px) { .config-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 680px) { .config-grid { grid-template-columns: 1fr; } .file-summary { flex-wrap: wrap; } .file-meta { margin-left: 0; } .file-name-input { width: 100%; } .progress-box { min-width: 100%; } }
</style>

