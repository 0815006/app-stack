<template>
  <div class="tool-page json-excel-page">
    <header class="tool-hero">
      <div>
        <span class="tool-eyebrow">STRUCTURED DATA EXPORT</span>
        <h1 class="tool-title">JSON 转 Excel</h1>
        <p class="tool-description">
          自动识别 JSON 中的叶子记录，将祖先字段铺平为宽表并拆分为多个 Sheet，支持字段筛选、预览与本地导出。
        </p>
      </div>
      <span class="tool-meta">本地处理 · 数据不上传</span>
    </header>

    <div class="json-excel-workspace">
      <section class="tool-panel input-panel" aria-label="JSON 输入与字段选择">
        <div class="tool-panel-header">
          <h2 class="tool-panel-title">
            <el-icon aria-hidden="true"><EditPen /></el-icon>
            输入 JSON
          </h2>
          <div class="tool-actions">
            <el-button text type="primary" size="small" @click="fillExample">
              <el-icon aria-hidden="true"><MagicStick /></el-icon>
              示例
            </el-button>
            <el-button type="primary" size="small" :disabled="!inputJson.trim()" :loading="analyzing" @click="analyze">
              <el-icon aria-hidden="true"><View /></el-icon>
              解析预览
            </el-button>
            <el-button text size="small" @click="clearAll">
              <el-icon aria-hidden="true"><Delete /></el-icon>
              清空
            </el-button>
          </div>
        </div>

        <div class="tool-panel-body input-body">
          <el-input
            v-model="inputJson"
            type="textarea"
            :rows="16"
            resize="vertical"
            aria-label="待转换的 JSON"
            placeholder="粘贴任意结构的 JSON 串（以最深层记录为一行，父级字段逐层铺开，几套叶子记录就几张 Sheet）..."
            @input="handleInputChange"
          />

          <div class="parse-status" aria-live="polite">
            <span v-if="!analyzed" class="status-idle">
              <el-icon aria-hidden="true"><InfoFilled /></el-icon>
              尚未解析
            </span>
            <span v-else-if="parseError" class="status-error">
              <el-icon aria-hidden="true"><CircleClose /></el-icon>
              {{ parseError }}
            </span>
            <span v-else class="status-ok">
              <el-icon aria-hidden="true"><CircleCheck /></el-icon>
              合法 JSON · 顶层{{ rootType }} · {{ leafCount }} 套叶子记录 · {{ sheetCount }} 个 Sheet · {{ totalRows }} 行数据{{ fieldTip }}
            </span>
            <span v-if="bigintCount" class="status-bigint">
              <el-icon aria-hidden="true"><Warning /></el-icon>
              {{ bigintCount }} 处超出安全范围的整数已按文本保真，避免 ID 失真或科学计数法
            </span>
            <span v-if="stale" class="status-stale">
              <el-icon aria-hidden="true"><WarningFilled /></el-icon>
              输入已变更，预览与导出仍为上次解析结果
            </span>
          </div>

          <div v-if="shapeRoots.length" class="tree-panel">
            <div class="tree-header">
              <div class="tree-title">
                <span>字段勾选</span>
                <em>{{ pickedCount }}/{{ selectableCount }}</em>
                <el-tag v-if="treeDirty" size="small" type="warning">未应用</el-tag>
              </div>
              <div class="tree-actions">
                <el-button text size="small" @click="checkAll">全选</el-button>
                <el-button text size="small" @click="checkNone">全不选</el-button>
                <el-button text size="small" @click="toggleExpand">
                  {{ expandAll ? '折叠全部' : '展开全部' }}
                </el-button>
                <el-button type="primary" size="small" :disabled="!treeDirty" :loading="analyzing" @click="applySelection">
                  应用勾选
                </el-button>
              </div>
            </div>

            <el-tree
              ref="shapeTree"
              class="shape-tree"
              :data="shapeRoots"
              :props="treeProps"
              node-key="key"
              show-checkbox
              check-strictly
              default-expand-all
              :expand-on-click-node="false"
              @check="onTreeCheck"
            >
              <template #default="{ data }">
                <span class="tree-node" :class="{ 'is-locked': data.locked, 'is-off': !data.locked && !isChecked(data.key) }">
                  <span class="tree-node-name">{{ data.name }}</span>
                  <span class="tree-node-meta">
                    {{ data.typeText }}<template v-if="data.countText"> · {{ data.countText }}</template>
                  </span>
                  <el-tag v-if="data.locked" size="small" type="info">{{ data.role }}</el-tag>
                  <span v-else class="tree-node-role">{{ data.role }}</span>
                </span>
              </template>
            </el-tree>

            <p class="tree-tip">
              锁定项属于结构节点，取消会改变一行对应一个叶子记录的规则；勾选仅筛选列，不改变 Sheet 数与行数。
            </p>
          </div>
        </div>
      </section>

      <section class="tool-panel output-panel" aria-label="Sheet 预览">
        <div class="tool-panel-header">
          <h2 class="tool-panel-title">
            <el-icon aria-hidden="true"><DataAnalysis /></el-icon>
            Sheet 拆分预览
          </h2>
        </div>

        <div class="option-bar" aria-label="导出选项">
          <el-checkbox v-model="opts.fillEmptyLeafRows" @change="analyze">无子记录时补行</el-checkbox>
          <el-checkbox v-model="opts.dedupMarks" @change="analyze">父层 _uniq 标记列</el-checkbox>
          <el-checkbox v-model="opts.includeStructTree" @change="analyze">生成 _结构树</el-checkbox>
          <el-checkbox v-model="opts.includeOverview" @change="analyze">生成 _结构总览</el-checkbox>
          <el-checkbox v-model="opts.includeMeta" @change="analyze">附带 _meta</el-checkbox>
          <el-select v-model="opts.booleanAs" size="small" aria-label="布尔值格式" class="boolean-select" @change="analyze">
            <el-option label="布尔 true/false" value="text" />
            <el-option label="布尔 是/否" value="cn" />
            <el-option label="布尔 1/0" value="number" />
          </el-select>
        </div>

        <div class="output-content">
          <div v-if="!sheetCount" class="empty-state">
            <el-icon aria-hidden="true"><Document /></el-icon>
            <p>粘贴 JSON 后点击“解析预览”</p>
            <span>叶子记录成行，祖先字段铺到根，每套叶子记录生成一张表。</span>
          </div>

          <div v-else class="preview-wrap">
            <el-alert
              v-for="(warning, index) in warnings"
              :key="`${warning.key}-${index}`"
              :title="warning.msg"
              :type="warning.level === 'warn' ? 'warning' : 'info'"
              :closable="false"
              show-icon
              class="warning-item"
            />

            <el-tabs v-model="activeSheet" type="card" class="sheet-tabs">
              <el-tab-pane v-for="sheet in sheets" :key="sheet.name" :name="sheet.name" :label="tabLabel(sheet)">
                <div class="sheet-meta">
                  <el-tag size="small" :type="kindTagType(sheet)">{{ kindLabel(sheet) }}</el-tag>
                  <span>JSON 路径：{{ sheet.path || '（工具表）' }}</span>
                  <span>{{ sheet.rows.length }} 行 × {{ sheet.columns.length }} 列</span>
                  <span v-if="sheet.rows.length > previewLimit">预览前 {{ previewLimit }} 行，导出为全量</span>
                  <span v-if="uniqHint(sheet)" class="meta-hint">
                    按父级计数请用 SUM({{ uniqHint(sheet) }}), 直接数行数会按子记录翻倍
                  </span>
                </div>

                <el-table
                  :data="previewRows(sheet)"
                  border
                  size="small"
                  max-height="min(390px, 55vh)"
                  class="preview-table"
                >
                  <el-table-column
                    v-for="(column, columnIndex) in sheet.columns"
                    :key="column.key"
                    :prop="`c${columnIndex}`"
                    :label="column.name"
                    min-width="130"
                    show-overflow-tooltip
                  >
                    <template #header>
                      <span :class="{ 'column-internal': column.internal }" :title="columnTip(column)">
                        {{ column.name }}
                      </span>
                    </template>
                  </el-table-column>
                </el-table>
              </el-tab-pane>
            </el-tabs>
          </div>
        </div>
      </section>
    </div>

    <div class="action-bar">
      <el-input v-model="fileName" aria-label="导出文件名" placeholder="导出文件名" class="file-name-input">
        <template #prefix><el-icon aria-hidden="true"><Document /></el-icon></template>
      </el-input>
      <el-button type="primary" :disabled="!sheetCount" :loading="exporting" @click="exportExcel">
        <el-icon aria-hidden="true"><Download /></el-icon>
        导出 Excel
      </el-button>
      <el-button type="success" :disabled="!sheetCount" @click="copyCurrentSheet">
        <el-icon aria-hidden="true"><CopyDocument /></el-icon>
        复制当前 Sheet
      </el-button>
      <el-button @click="clearAll">
        <el-icon aria-hidden="true"><Delete /></el-icon>
        清空
      </el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, reactive, ref } from 'vue'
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
  View,
  Warning,
  WarningFilled,
} from '@element-plus/icons-vue'
import type { WorkSheet } from 'xlsx'
import copyToClipboard from '@/utils/clipboard'
import {
  columnWidths,
  describeShapeTree,
  displayValue,
  jsonToSheets,
  parseJsonSafe,
  sheetToMatrix,
} from '@/utils/jsonToSheets'
import type {
  BooleanAs,
  EngineWarning,
  ParseResult,
  ShapeNode,
  ShapeTreeResult,
  Sheet,
  SheetColumn,
} from '@/utils/jsonToSheets'

interface Options {
  fillEmptyLeafRows: boolean
  dedupMarks: boolean
  includeStructTree: boolean
  includeOverview: boolean
  includeMeta: boolean
  booleanAs: BooleanAs
}

interface ShapeTreeExposed {
  setCheckedKeys(keys: string[]): void
  store?: {
    nodesMap?: Record<string, { expanded: boolean; childNodes?: unknown[] }>
  }
}

const previewLimit = 20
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
const bigintCount = ref(0)
const shapeResult = ref<ShapeTreeResult | null>(null)
const shapeRoots = ref<ShapeNode[]>([])
const lockedKeys = ref<string[]>([])
const selectableKeys = ref<string[]>([])
const checkedKeys = ref<string[]>([])
const appliedExcluded = ref<string[]>([])
const lastParsed = ref<ParseResult | null>(null)
const expandAll = ref(true)
const shapeTree = ref<ShapeTreeExposed | null>(null)
const treeProps = { children: 'children', label: 'name' }
const opts = reactive<Options>({
  fillEmptyLeafRows: true,
  dedupMarks: true,
  includeStructTree: true,
  includeOverview: true,
  includeMeta: false,
  booleanAs: 'text',
})

const sheetCount = computed(() => sheets.value.length)
const totalRows = computed(() => sheets.value.reduce((sum, sheet) => sum + (sheet.kind === 'data' ? sheet.rows.length : 0), 0))
const leafCount = computed(() => sheets.value.filter((sheet) => sheet.kind === 'data').length)
const rootType = computed(() => {
  const text = inputJson.value.trim()
  if (!text) return ' -'
  if (text.charAt(0) === '[') return '数组'
  if (text.charAt(0) === '{') return '对象'
  return '标量'
})
const selectableCount = computed(() => selectableKeys.value.length)
const pickedCount = computed(() => {
  const checked = new Set(checkedKeys.value)
  return selectableKeys.value.filter((key) => checked.has(key)).length
})
const pendingExcluded = computed(() => {
  const checked = new Set(checkedKeys.value)
  return selectableKeys.value.filter((key) => !checked.has(key))
})
const treeDirty = computed(() => {
  if (pendingExcluded.value.length !== appliedExcluded.value.length) return true
  const applied = new Set(appliedExcluded.value)
  return pendingExcluded.value.some((key) => !applied.has(key))
})
const fieldTip = computed(() => {
  if (!selectableKeys.value.length || !appliedExcluded.value.length) return ''
  return ` · 字段 ${selectableKeys.value.length - appliedExcluded.value.length}/${selectableKeys.value.length}（已勾掉 ${appliedExcluded.value.length}）`
})

function handleInputChange(): void {
  analyzed.value = false
  stale.value = sheets.value.length > 0
}

async function analyze(): Promise<void> {
  analyzed.value = false
  stale.value = false
  parseError.value = ''
  sheets.value = []
  warnings.value = []
  activeSheet.value = ''
  bigintCount.value = 0
  clearShapeState()
  const text = inputJson.value.trim()
  if (!text) return

  analyzing.value = true
  await nextTick()
  try {
    const parsed = parseJsonSafe(text)
    if (!parsed.ok) {
      parseError.value = describeParseError(parsed.error?.message ?? '未知解析错误', text)
      analyzed.value = true
      return
    }
    bigintCount.value = parsed.bigints.length
    lastParsed.value = parsed
    applyShape(describeShapeTree(parsed.data))
    renderSheets([])
    analyzed.value = true
  } catch (error) {
    parseError.value = error instanceof Error ? error.message : '未知解析错误'
    analyzed.value = true
    ElMessage.error(`解析失败：${parseError.value}`)
  } finally {
    analyzing.value = false
  }
}

function renderSheets(excluded: string[]): void {
  const parsed = lastParsed.value
  if (!parsed) return
  const result = jsonToSheets(parsed.data, {
    ...opts,
    excluded,
    leaves: shapeResult.value?.leaves ?? null,
    shape: shapeResult.value,
  })
  sheets.value = result.sheets
  warnings.value = result.warnings
  activeSheet.value = result.sheets[0]?.name ?? ''
  appliedExcluded.value = [...excluded]
  if (!fileName.value) fileName.value = buildFileName()
  if (!result.sheets.length) ElMessage.warning('未识别到可导出的数据')
}

function applyShape(shape: ShapeTreeResult): void {
  shapeResult.value = shape.nodes.length ? shape : null
  if (!shapeResult.value) return
  shapeRoots.value = shape.tree
  lockedKeys.value = [...shape.lockedKeys]
  selectableKeys.value = [...shape.selectableKeys]
  checkedKeys.value = [...shape.lockedKeys, ...shape.selectableKeys]
  expandAll.value = true
  nextTick(() => shapeTree.value?.setCheckedKeys(checkedKeys.value))
}

function clearShapeState(): void {
  shapeResult.value = null
  shapeRoots.value = []
  lockedKeys.value = []
  selectableKeys.value = []
  checkedKeys.value = []
  appliedExcluded.value = []
  lastParsed.value = null
}

function isChecked(key: string): boolean {
  return checkedKeys.value.includes(key)
}

function onTreeCheck(data: ShapeNode, info: { checkedKeys: string[] }): void {
  if (lockedKeys.value.includes(data.key)) {
    nextTick(() => shapeTree.value?.setCheckedKeys(checkedKeys.value))
    ElMessage.info(`「${data.name}」是${data.role ?? '结构节点'}，属结构节点，不可取消`)
    return
  }
  checkedKeys.value = [...info.checkedKeys]
}

function setChecked(keys: string[]): void {
  checkedKeys.value = [...keys]
  shapeTree.value?.setCheckedKeys(checkedKeys.value)
}

function checkAll(): void {
  setChecked([...lockedKeys.value, ...selectableKeys.value])
}

function checkNone(): void {
  setChecked(lockedKeys.value)
}

function toggleExpand(): void {
  const nodesMap = shapeTree.value?.store?.nodesMap
  if (!nodesMap) return
  const target = !expandAll.value
  Object.values(nodesMap).forEach((node) => {
    if (node.childNodes?.length) node.expanded = target
  })
  expandAll.value = target
}

async function applySelection(): Promise<void> {
  if (!lastParsed.value) return
  const excluded = [...pendingExcluded.value]
  analyzing.value = true
  await nextTick()
  try {
    renderSheets(excluded)
    ElMessage.success(excluded.length ? `已按勾选过滤 ${excluded.length} 个字段（行数与 Sheet 数不变）` : '已恢复全部字段')
  } catch (error) {
    ElMessage.error(`应用勾选失败：${error instanceof Error ? error.message : '未知错误'}`)
  } finally {
    analyzing.value = false
  }
}

function describeParseError(message: string, text: string): string {
  const matched = /position (\d+)/.exec(message)
  if (!matched) return `JSON 解析失败：${message}`
  const position = Number(matched[1])
  const before = text.slice(0, position)
  const line = before.split('\n').length
  const column = position - before.lastIndexOf('\n')
  return `JSON 解析失败：第 ${line} 行第 ${column} 列附近（${message}）`
}

function buildFileName(): string {
  const now = new Date()
  const pad = (value: number): string => (value < 10 ? `0${value}` : String(value))
  return `json-export-${now.getFullYear()}${pad(now.getMonth() + 1)}${pad(now.getDate())}-${pad(now.getHours())}${pad(now.getMinutes())}`
}

function tabLabel(sheet: Sheet): string {
  return sheet.kind === 'data' ? `${sheet.name} ${sheet.rows.length}×${sheet.columns.length}` : sheet.name
}

function kindLabel(sheet: Sheet): string {
  if (sheet.kind === 'meta') return '元数据表'
  if (sheet.kind === 'overview') return '结构总览'
  if (sheet.kind === 'struct') return '结构树（全量 JSON 结构）'
  const chain = sheet.leafChain.join(' → ')
  return `叶子宽表（一行 = 一个 ${chain.split(' → ').pop() || '记录'}）`
}

function kindTagType(sheet: Sheet): 'primary' | 'success' | 'info' | 'warning' {
  if (sheet.kind === 'meta') return 'warning'
  if (sheet.kind === 'overview') return 'info'
  if (sheet.kind === 'struct') return 'success'
  return 'primary'
}

function columnTip(column: SheetColumn): string {
  const source = column.sourcePath.startsWith('#') ? '（标记列，非 JSON 字段）' : column.sourcePath
  const missing = column.missing ? `，缺字段 ${column.missing} 行` : ''
  return `${source}（${column.type}，非空率 ${column.rate}%${missing}）`
}

function uniqHint(sheet: Sheet): string {
  if (sheet.kind !== 'data') return ''
  return sheet.columns
    .filter((column) => String(column.name).includes('._uniq'))
    .map((column) => column.name)
    .join('、')
}

function previewRows(sheet: Sheet): Record<string, string>[] {
  return sheet.rows.slice(0, previewLimit).map((row) => {
    const item: Record<string, string> = {}
    sheet.columns.forEach((column, index) => {
      item[`c${index}`] = displayValue(row[column.key], opts.booleanAs)
    })
    return item
  })
}

async function exportExcel(): Promise<void> {
  if (!sheets.value.length) {
    ElMessage.warning('请先解析 JSON')
    return
  }
  exporting.value = true
  try {
    const loaded = await import('xlsx')
    const fallback = loaded as unknown as { default?: typeof loaded }
    const XLSX = 'utils' in loaded ? loaded : fallback.default ?? loaded
    const workbook = XLSX.utils.book_new()
    const skipped: string[] = []

    sheets.value.forEach((sheet) => {
      const matrix = sheetToMatrix(sheet, opts.booleanAs)
      if (!matrix.header.length) {
        skipped.push(sheet.name)
        return
      }
      const worksheet = {} as WorkSheet
      const allRows = [matrix.header, ...matrix.rows]
      allRows.forEach((cells, rowIndex) => {
        cells.forEach((cell, columnIndex) => {
          if (!cell) return
          const address = XLSX.utils.encode_cell({ r: rowIndex, c: columnIndex })
          Object.assign(worksheet, { [address]: cell })
        })
      })
      worksheet['!ref'] = XLSX.utils.encode_range({
        s: { r: 0, c: 0 },
        e: { r: allRows.length - 1, c: matrix.header.length - 1 },
      })
      worksheet['!cols'] = columnWidths(sheet, opts.booleanAs)
      XLSX.utils.book_append_sheet(workbook, worksheet, sheet.name)
    })

    if (!workbook.SheetNames.length) {
      ElMessage.error('没有可导出的 Sheet')
      return
    }
    const name = (fileName.value || 'json-export').replace(/[\\/:?*\[\]]/g, '').trim() || 'json-export'
    XLSX.writeFile(workbook, `${name}.xlsx`)
    const suffix = skipped.length ? `，跳过空表：${skipped.join('、')}` : ''
    ElMessage.success(`已导出 ${workbook.SheetNames.length} 个 Sheet${suffix}`)
  } catch (error) {
    ElMessage.error(`导出失败：${error instanceof Error ? error.message : '未知错误'}`)
  } finally {
    exporting.value = false
  }
}

async function copyCurrentSheet(): Promise<void> {
  const sheet = sheets.value.find((item) => item.name === activeSheet.value)
  if (!sheet) {
    ElMessage.warning('没有可复制的内容')
    return
  }
  const lines = [sheet.columns.map((column) => column.name).join('\t')]
  sheet.rows.slice(0, 500).forEach((row) => {
    lines.push(sheet.columns.map((column) => displayValue(row[column.key], opts.booleanAs).replace(/\t/g, ' ')).join('\t'))
  })
  try {
    await copyToClipboard(lines.join('\n'))
    ElMessage.success(`已复制前 ${Math.min(sheet.rows.length, 500)} 行（TSV，可直接粘贴进 Excel）`)
  } catch {
    ElMessage.error('复制失败')
  }
}

function clearAll(): void {
  inputJson.value = ''
  analyzed.value = false
  stale.value = false
  parseError.value = ''
  sheets.value = []
  warnings.value = []
  activeSheet.value = ''
  bigintCount.value = 0
  fileName.value = ''
  expandAll.value = true
  clearShapeState()
}

function fillExample(): void {
  inputJson.value = JSON.stringify({
    code: 1,
    msg: 'MSG_SUCCESS',
    data: {
      examTitle: '2026年测试经理（性能非功能）认证测评',
      score: 81.5,
      passMark: 60,
      questionList: [
        {
          questionId: 23336909,
          context: '性能测试中（ ）问题原则上不允许遗留。',
          sort: 1,
          questionType: '单选题',
          correct: true,
          userAnswerId: 588899076176306200,
          optionList: [
            { optionId: 43998353, context: '涉及监管', sort: 1, correct: false, select: false },
            { optionId: 43998355, context: '一般问题', sort: 2, correct: false, select: true },
          ],
        },
        {
          questionId: 23337001,
          context: '稳定性测试中内存缓慢增长就一定存在问题。',
          sort: 2,
          questionType: '判断题',
          correct: false,
          userAnswerId: 588899076176306200,
          optionList: [],
        },
      ],
    },
  }, null, 2)
  analyze()
}
</script>

<style scoped>
.json-excel-workspace {
  display: grid;
  grid-template-columns: minmax(360px, 0.9fr) minmax(0, 1.35fr);
  gap: 16px;
  align-items: start;
}

.input-panel,
.output-panel {
  min-height: 660px;
}

.input-body {
  gap: 14px;
}

.input-body :deep(.el-textarea__inner) {
  font-family: 'Cascadia Code', Consolas, Monaco, monospace;
  font-size: 12px;
  line-height: 1.6;
}

.parse-status {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-height: 38px;
  color: var(--color-muted-foreground);
  font-size: 12px;
}

.parse-status > span {
  display: flex;
  align-items: flex-start;
  gap: 6px;
}

.status-ok { color: var(--el-color-success); }
.status-error { color: var(--el-color-danger); }
.status-bigint { color: var(--el-color-warning); }
.status-stale { color: var(--el-color-warning); }

.tree-panel {
  overflow: hidden;
  border: 1px solid var(--color-border);
  border-radius: 10px;
}

.tree-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 8px 10px;
  background: #f8fafc;
  border-bottom: 1px solid var(--color-border);
}

.tree-title {
  display: flex;
  align-items: center;
  gap: 6px;
  color: #334155;
  font-size: 13px;
  font-weight: 700;
}

.tree-title em {
  color: #64748b;
  font-size: 11px;
  font-style: normal;
  font-weight: 500;
}

.tree-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 2px;
}

.shape-tree {
  max-height: 260px;
  overflow: auto;
  padding: 6px 4px;
}

.tree-node {
  display: inline-flex;
  min-width: 0;
  align-items: center;
  gap: 6px;
  color: #334155;
  font-size: 12px;
}

.tree-node.is-locked { color: #1e293b; }
.tree-node.is-off { opacity: 0.55; }
.tree-node-name { font-weight: 600; }
.tree-node-meta { color: #94a3b8; }
.tree-node-role { color: #7c3aed; }

.tree-tip {
  margin: 0;
  padding: 8px 10px;
  color: #64748b;
  font-size: 11px;
  line-height: 1.6;
  background: #f8fafc;
  border-top: 1px solid var(--color-border);
}

.option-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px 14px;
  padding: 10px 16px;
  background: #f8fafc;
  border-bottom: 1px solid var(--color-border);
}

.boolean-select {
  width: 154px;
  margin-left: auto;
}

.output-content {
  min-height: 0;
  flex: 1;
  padding: 14px 16px 16px;
  overflow: hidden;
}

.empty-state {
  display: flex;
  min-height: 450px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: #94a3b8;
  text-align: center;
}

.empty-state .el-icon {
  font-size: 42px;
}

.empty-state p {
  margin: 0;
  color: #475569;
  font-weight: 700;
}

.empty-state span {
  max-width: 420px;
  font-size: 13px;
  line-height: 1.6;
}

.preview-wrap {
  height: 100%;
}

.warning-item {
  margin-bottom: 8px;
}

.sheet-tabs :deep(.el-tabs__header) {
  margin-bottom: 12px;
}

.sheet-tabs :deep(.el-tabs__item) {
  max-width: 260px;
  overflow: hidden;
  text-overflow: ellipsis;
}

.sheet-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 12px;
  margin-bottom: 12px;
  color: #64748b;
  font-size: 12px;
}

.meta-hint {
  color: var(--el-color-warning);
}

.column-internal {
  color: #7c3aed;
  font-weight: 600;
}

.action-bar {
  position: sticky;
  bottom: 12px;
  z-index: 20;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 16px;
  padding: 12px 14px;
  background: var(--color-card);
  border: 1px solid var(--color-border);
  border-radius: 12px;
  box-shadow: 0 -6px 20px rgba(15, 23, 42, 0.08);
}

.file-name-input {
  width: 240px;
}

@media (min-width: 1280px) {
  .json-excel-workspace {
    grid-template-columns: minmax(360px, 0.82fr) minmax(0, 1.5fr);
  }
}

@media (max-width: 1100px) {
  .json-excel-workspace {
    grid-template-columns: 1fr;
  }

  .input-panel,
  .output-panel {
    min-height: auto;
  }
}

@media (max-width: 680px) {
  .boolean-select {
    width: 100%;
    margin-left: 0;
  }

  .file-name-input {
    width: 100%;
  }
}
</style>
