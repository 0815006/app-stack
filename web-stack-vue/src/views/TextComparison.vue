<template>
  <div class="tool-page text-comparison-page">
    <header class="tool-hero">
      <div>
        <span class="tool-eyebrow">LOCAL DIFF WORKBENCH</span>
        <h1 class="tool-title">文本比对</h1>
        <p class="tool-description">
          对照两个文本文件，定位行级、字符级及 JSON 语义差异，并在浏览器内直接修正目标文件。
        </p>
      </div>
      <span class="tool-meta">本地处理 · 数据不上传</span>
    </header>

    <section class="comparison-shell" aria-label="文本比对工作区">
      <div class="comparison-toolbar">
        <div class="toolbar-group toolbar-status">
          <el-tag v-if="leftFileName" size="small" effect="plain">
            左：{{ leftFileType.toUpperCase() }}
          </el-tag>
          <el-tag v-if="rightFileName" size="small" effect="plain">
            右：{{ rightFileType.toUpperCase() }}
          </el-tag>
          <el-tag v-if="hasLineEndingDiff" size="small" type="warning" effect="plain">
            换行符差异：{{ leftLineEnding }} ↔ {{ rightLineEnding }}
          </el-tag>
          <el-tag v-if="isLargeFileMode" size="small" type="danger" effect="plain">大文件模式</el-tag>
        </div>

        <el-radio-group v-model="diffMode" size="small" aria-label="比对模式" @change="handleDiffModeChange">
          <el-radio-button value="line">行级比对</el-radio-button>
          <el-radio-button value="semantic" :disabled="!canSemanticDiff">语义比对</el-radio-button>
        </el-radio-group>

        <div class="toolbar-group toolbar-options">
          <el-tooltip content="忽略 LF 与 CRLF 的换行符差异" placement="bottom">
            <el-switch
              v-model="ignoreLineEnding"
              active-text="忽略换行"
              size="small"
              @change="recompute"
            />
          </el-tooltip>
          <el-tooltip content="忽略空白字符差异，YAML 缩进除外" placement="bottom">
            <el-switch
              v-model="ignoreWhitespace"
              active-text="忽略空白"
              size="small"
              @change="recompute"
            />
          </el-tooltip>
          <el-tooltip content="仅隐藏敏感内容，不改变待保存的原文" placement="bottom">
            <el-switch v-model="maskEnabled" active-text="脱敏" size="small" />
          </el-tooltip>
        </div>

        <div class="toolbar-group toolbar-actions">
          <el-tooltip v-if="hasSyntaxTarget" :content="syntaxTooltip" placement="bottom">
            <el-tag size="small" :type="syntaxOk ? 'success' : 'danger'" effect="plain">
              语法{{ syntaxOk ? '正常' : '错误' }}
            </el-tag>
          </el-tooltip>
          <el-button size="small" :disabled="undoStack.length === 0" @click="undo">
            <el-icon aria-hidden="true"><RefreshLeft /></el-icon>
            回退
          </el-button>
          <el-button size="small" :disabled="!rightOriginalContent" @click="reloadRight">
            <el-icon aria-hidden="true"><Refresh /></el-icon>
            重新加载
          </el-button>
          <el-button type="danger" plain size="small" :disabled="!hasComparisonSession" @click="clearComparison">
            <el-icon aria-hidden="true"><Delete /></el-icon>
            清空
          </el-button>
          <el-button type="primary" size="small" :disabled="!rightContent" @click="showSaveDialog">
            <el-icon aria-hidden="true"><Download /></el-icon>
            保存
          </el-button>
        </div>
      </div>

      <div class="comparison-body">
        <div v-if="!leftContent || !rightContent" class="file-loader-grid">
          <button
            v-for="side in fileSides"
            :key="side"
            type="button"
            class="file-loader"
            :class="{ 'drop-active': side === 'left' ? leftDropActive : rightDropActive }"
            @click="triggerFileInput(side)"
            @dragenter.prevent="setDropActive(side, true)"
            @dragover.prevent="setDropActive(side, true)"
            @dragleave.prevent="setDropActive(side, false)"
            @drop.prevent="handleDrop(side, $event)"
          >
            <template v-if="side === 'left' ? leftContent : rightContent">
              <el-icon class="loaded-icon" aria-hidden="true"><DocumentChecked /></el-icon>
              <span class="loaded-title">{{ side === 'left' ? '参照文件' : '目标文件' }}已加载</span>
              <span class="loaded-filename">
                {{ side === 'left' ? leftFileName : rightFileName }}
              </span>
              <span class="loaded-meta">
                {{ formatFileSize(side === 'left' ? leftFileSize : rightFileSize) }}
              </span>
              <span class="drop-sub">拖拽或点击可替换文件</span>
            </template>
            <template v-else>
              <el-icon class="upload-icon" aria-hidden="true"><Upload /></el-icon>
              <span class="loaded-title">拖拽{{ side === 'left' ? '参照' : '目标' }}文件到此处</span>
              <span class="drop-sub">或点击选择本地文件</span>
              <span class="drop-sub">支持 JSON、YAML、Properties、Markdown、XML 等文本格式</span>
            </template>
          </button>
        </div>

        <template v-else>
          <div
            ref="viewport"
            class="diff-viewport"
            tabindex="0"
            aria-label="差异结果"
            @scroll="onViewportScroll"
            @dragenter.prevent="handleViewportDragEnter"
            @dragover.prevent="handleViewportDragOver"
            @dragleave.prevent="viewportDropSide = ''"
            @drop.prevent="handleViewportDrop"
          >
            <div class="sticky-header-row">
              <div class="file-heading">
                <span class="file-label">参照文件（只读）</span>
                <span class="file-name" :title="leftFileName">{{ leftFileName }}</span>
                <el-tag v-if="leftLineEnding" size="small" effect="plain">{{ leftLineEnding }}</el-tag>
              </div>
              <div class="gutter-heading">操作</div>
              <div class="file-heading">
                <span class="file-label">目标文件（可编辑）</span>
                <span class="file-name" :title="rightFileName">{{ rightFileName }}</span>
                <el-tag v-if="rightLineEnding" size="small" effect="plain">{{ rightLineEnding }}</el-tag>
                <el-tag v-if="isModified" size="small" type="warning" effect="dark">已修改</el-tag>
              </div>
            </div>

            <div
              v-for="(row, idx) in displayLines"
              :key="idx"
              class="diff-row"
              :class="rowClasses(row, idx)"
              :data-index="idx"
            >
              <div class="line-cell line-cell-left">
                <span class="line-number">{{ row.leftLine?.number ?? '' }}</span>
                <div class="line-content" :class="lineContentClass(row, 'left')">
                  <template v-if="row.leftLine">
                    <template v-if="row.type === 'modified' && row.charDiffs">
                      <span
                        v-for="(segment, segmentIdx) in leftCharSegments(row)"
                        :key="segmentIdx"
                        :class="charSegmentClass(segment, 'left')"
                      >{{ maskLine(segment.value) }}</span>
                    </template>
                    <span v-else>{{ maskLine(row.leftLine.content) }}</span>
                  </template>
                  <span v-else class="placeholder-line">&nbsp;</span>
                </div>
              </div>

              <div class="gutter-cell">
                <span v-if="row.type !== 'equal'" class="diff-indicator" :class="'indicator-' + row.type"></span>
                <el-tooltip v-if="row.type === 'added'" content="复制整行到右侧" placement="top">
                  <button type="button" class="gutter-button copy-button" aria-label="复制整行" @click="copyLineToRight(idx)">
                    <el-icon aria-hidden="true"><ArrowRight /></el-icon>
                  </button>
                </el-tooltip>
                <el-tooltip v-if="row.type === 'modified'" content="用左侧整行覆盖右侧" placement="top">
                  <button type="button" class="gutter-button copy-button" aria-label="覆盖右侧整行" @click="replaceRightLine(idx)">
                    <el-icon aria-hidden="true"><ArrowRight /></el-icon>
                  </button>
                </el-tooltip>
                <el-tooltip
                  v-if="row.semanticOrderDiff && diffMode === 'semantic'"
                  :content="semanticTooltip(row.semanticOrderDiff)"
                  placement="top"
                >
                  <button
                    type="button"
                    class="gutter-button reorder-button"
                    aria-label="按参照文件键序重排"
                    @click="reorderSemanticLine(idx, row.semanticOrderDiff)"
                  >
                    <el-icon aria-hidden="true"><Sort /></el-icon>
                  </button>
                </el-tooltip>
              </div>

              <div class="line-cell line-cell-right">
                <span class="line-number">{{ row.rightLine?.number ?? '' }}</span>
                <div
                  class="line-content editable-line"
                  :class="lineContentClass(row, 'right')"
                  @dblclick="row.rightLine ? startEditLine(idx) : startAddLine(idx)"
                >
                  <button
                    v-if="row.type === 'deleted'"
                    type="button"
                    class="delete-line-button"
                    title="删除此行"
                    aria-label="删除右侧此行"
                    @click.stop="deleteRightLine(idx)"
                  >
                    <el-icon aria-hidden="true"><Close /></el-icon>
                  </button>

                  <input
                    v-if="editingLineIdx === idx"
                    ref="lineEditor"
                    class="line-editor"
                    :value="editBuffer"
                    aria-label="编辑右侧行"
                    @input="onLineEdit"
                    @blur="finishEditLine"
                    @keydown.enter.prevent="finishEditLine"
                    @keydown.esc.prevent="cancelEditLine"
                  />
                  <template v-else-if="row.rightLine">
                    <template v-if="row.type === 'modified' && row.charDiffs">
                      <span
                        v-for="(segment, segmentIdx) in rightCharSegments(row)"
                        :key="segmentIdx"
                        :class="charSegmentClass(segment, 'right')"
                        :title="segment.type === 'added' ? '双击可替换该片段' : ''"
                        @dblclick.stop="fragmentReplace(idx, row, segmentIdx)"
                      >{{ maskLine(segment.value) }}</span>
                    </template>
                    <span v-else>{{ maskLine(row.rightLine.content) }}</span>
                  </template>
                  <span v-else class="placeholder-line editable-placeholder" title="双击添加新行">
                    双击添加新行
                  </span>
                </div>
              </div>
            </div>
          </div>

          <DiffMinimap
            :aligned-lines="displayLines"
            :total-lines="displayLines.length"
            :visible-start="visibleStart"
            :visible-count="visibleCount"
            :stats="diffStats"
            @scroll-to="scrollToLine"
            @prev-diff="navigateDiff(-1)"
            @next-diff="navigateDiff(1)"
          />
          <DiffSummaryPanel
            :original-diffs="originalDiffList"
            :change-log="changeLog"
            :remaining-diffs="remainingDiffList"
            @locate-diff="scrollToLine"
            @clear-changes="clearChangeLog"
            @toggle="onSummaryToggle"
          />
        </template>

        <div v-if="viewportDropSide" class="drop-overlay" aria-live="polite">
          <div class="drop-overlay-card">
            <el-icon aria-hidden="true"><Upload /></el-icon>
            释放以替换{{ viewportDropSide === 'left' ? '参照' : '目标' }}文件
          </div>
        </div>
      </div>
    </section>

    <input
      ref="fileInputLeft"
      class="hidden-input"
      type="file"
      accept=".properties,.yml,.yaml,.json,.md,.xml,.ini,.cfg,.conf,.env,.toml,.txt"
      @change="handleFileInput('left', $event)"
    />
    <input
      ref="fileInputRight"
      class="hidden-input"
      type="file"
      accept=".properties,.yml,.yaml,.json,.md,.xml,.ini,.cfg,.conf,.env,.toml,.txt"
      @change="handleFileInput('right', $event)"
    />

    <el-dialog v-model="saveDialogVisible" title="保存文件" width="min(520px, 92vw)" :close-on-click-modal="false">
      <el-alert v-if="!syntaxOk" title="当前文件存在语法错误，强制保存可能导致应用无法启动。" type="error" :closable="false" show-icon>
        <template #default>
          <span v-if="syntaxStatus.right">{{ syntaxStatus.right }}</span>
        </template>
      </el-alert>
      <el-form label-width="92px" class="save-form">
        <el-form-item label="保存方式">
          <el-radio-group v-model="saveMode">
            <el-radio value="new">另存为新文件</el-radio>
            <el-radio value="overwrite">覆盖原文件</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="saveMode === 'new'" label="文件名">
          <el-input v-model="saveNewName" placeholder="请输入文件名" />
        </el-form-item>
        <el-form-item v-else>
          <el-alert title="覆盖保存后将清空撤销记录，建议优先另存为新文件。" type="warning" :closable="false" show-icon />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="saveDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="doSave">{{ syntaxOk ? '确认保存' : '强制保存' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  ArrowRight,
  Close,
  Delete,
  DocumentChecked,
  Download,
  Refresh,
  RefreshLeft,
  Sort,
  Upload,
} from '@element-plus/icons-vue'
import DiffMinimap from '@/components/text-comparison/DiffMinimap.vue'
import DiffSummaryPanel from '@/components/text-comparison/DiffSummaryPanel.vue'
import type { ChangeLogItem, DiffListItem } from '@/components/text-comparison/types'
import {
  computeLineDiff,
  countDiffs,
  deepCompare,
  detectFileType,
  detectKeyOrderDiff,
  detectLineEnding,
  generateNewFileName,
  isLargeFile,
  joinLines,
  maskSensitiveContent,
  reorderByReference,
  splitLines,
  validateJson,
  validateYaml,
} from '@/utils/diffEngine'
import type { AlignedRow, CharDiffSegment, DiffStats, KeyOrderDiff } from '@/utils/diffEngine'

type FileSide = 'left' | 'right'

const fileSides: FileSide[] = ['left', 'right']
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
const originalDiffSnapshot = ref('')
const editingLineIdx = ref(-1)
const editBuffer = ref('')
const isLargeFileMode = ref(false)
const highlightRowIdx = ref(-1)
const visibleStart = ref(0)
const visibleCount = ref(30)
const currentDiffIdx = ref(-1)
const summaryCollapsed = ref(true)
const leftDropActive = ref(false)
const rightDropActive = ref(false)
const viewportDropSide = ref<FileSide | ''>('')
const saveDialogVisible = ref(false)
const saveMode = ref<'new' | 'overwrite'>('new')
const saveNewName = ref('')

const viewport = ref<HTMLDivElement | null>(null)
const fileInputLeft = ref<HTMLInputElement | null>(null)
const fileInputRight = ref<HTMLInputElement | null>(null)
let recomputeTimer: ReturnType<typeof setTimeout> | undefined
let flashTimer: ReturnType<typeof setTimeout> | undefined
let semanticFlashTimer: ReturnType<typeof setTimeout> | undefined

const leftFileType = computed(() => detectFileType(leftFileName.value))
const rightFileType = computed(() => detectFileType(rightFileName.value))
const leftLineEnding = computed(() => (leftOriginalContent.value ? detectLineEnding(leftOriginalContent.value) : ''))
const rightLineEnding = computed(() => (rightOriginalContent.value ? detectLineEnding(rightOriginalContent.value) : ''))
const hasLineEndingDiff = computed(() => Boolean(leftLineEnding.value && rightLineEnding.value && leftLineEnding.value !== rightLineEnding.value))
const canSemanticDiff = computed(() => {
  if (isLargeFileMode.value) return false
  const leftType = leftFileType.value
  const rightType = rightFileType.value
  return (leftType === 'json' || leftType === 'yaml') && (rightType === 'json' || rightType === 'yaml')
})
const isModified = computed(() => rightContent.value !== rightOriginalContent.value)
const hasComparisonSession = computed(() => Boolean(
  leftFileName.value || rightFileName.value || undoStack.value.length || changeLog.value.length,
))
const hasSyntaxTarget = computed(() => {
  const supported = new Set(['json', 'yaml'])
  return Boolean((leftContent.value && supported.has(leftFileType.value)) || (rightContent.value && supported.has(rightFileType.value)))
})
const syntaxOk = computed(() => !syntaxStatus.left && !syntaxStatus.right)
const syntaxTooltip = computed(() => [syntaxStatus.left ? `左侧：${syntaxStatus.left}` : '', syntaxStatus.right ? `右侧：${syntaxStatus.right}` : ''].filter(Boolean).join('；') || 'JSON / YAML 语法检查通过')
const diffIndices = computed(() => displayLines.value.flatMap((row, index) => (row.type === 'equal' ? [] : [index])))
const remainingDiffList = computed<DiffListItem[]>(() => buildDiffList(displayLines.value))

watch([leftContent, rightContent], debouncedRecompute)

function formatFileSize(bytes: number): string {
  if (!bytes) return ''
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`
}

function triggerFileInput(side: FileSide): void {
  const input = side === 'left' ? fileInputLeft.value : fileInputRight.value
  input?.click()
}

function handleFileInput(side: FileSide, event: Event): void {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (file) loadFile(file, side)
  input.value = ''
}

function setDropActive(side: FileSide, active: boolean): void {
  if (side === 'left') leftDropActive.value = active
  else rightDropActive.value = active
}

function handleDrop(side: FileSide, event: DragEvent): void {
  setDropActive(side, false)
  const file = event.dataTransfer?.files[0]
  if (file) loadFile(file, side)
}

function handleViewportDragEnter(event: DragEvent): void {
  updateViewportDropSide(event)
}

function handleViewportDragOver(event: DragEvent): void {
  updateViewportDropSide(event)
}

function updateViewportDropSide(event: DragEvent): void {
  if (!viewport.value) return
  const rect = viewport.value.getBoundingClientRect()
  viewportDropSide.value = event.clientX - rect.left < rect.width / 2 ? 'left' : 'right'
}

async function handleViewportDrop(event: DragEvent): Promise<void> {
  const side = viewportDropSide.value
  viewportDropSide.value = ''
  const file = event.dataTransfer?.files[0]
  if (!file || !side) return
  if (side === 'right' && isModified.value) {
    try {
      await ElMessageBox.confirm('右侧文件已修改，加载新文件将丢失当前修改。是否继续？', '提示', {
        confirmButtonText: '继续',
        cancelButtonText: '取消',
        type: 'warning',
      })
    } catch {
      return
    }
  }
  loadFile(file, side)
}

function loadFile(file: File, side: FileSide): void {
  const reader = new FileReader()
  reader.onload = () => {
    if (typeof reader.result !== 'string') return
    const content = reader.result
    if (side === 'left') {
      leftContent.value = content
      leftOriginalContent.value = content
      leftFileName.value = file.name
      leftFileSize.value = file.size
    } else {
      rightContent.value = content
      rightOriginalContent.value = content
      rightFileName.value = file.name
      rightFileSize.value = file.size
      undoStack.value = []
      changeLog.value = []
    }
    originalDiffSnapshot.value = ''
    const nextLargeMode = isLargeFile(file.size) || isLargeFile(leftFileSize.value) || isLargeFile(rightFileSize.value)
    isLargeFileMode.value = nextLargeMode
    if (nextLargeMode) {
      if (diffMode.value === 'semantic') diffMode.value = 'line'
      ElMessage.warning('文件较大（>5MB），已切换到大文件模式，仅支持行级比对')
    }
    recompute()
  }
  reader.onerror = () => ElMessage.error('文件读取失败，请确认文件可访问后重试')
  reader.readAsText(file)
}

function debouncedRecompute(): void {
  if (recomputeTimer) clearTimeout(recomputeTimer)
  recomputeTimer = setTimeout(recompute, 300)
}

function recompute(): void {
  if (!leftContent.value || !rightContent.value) {
    alignedLines.value = []
    displayLines.value = []
    diffStats.value = { added: 0, deleted: 0, modified: 0, equal: 0 }
    return
  }

  const leftLines = splitLines(leftContent.value)
  const rightLines = splitLines(rightContent.value)
  const isYaml = leftFileType.value === 'yaml' || rightFileType.value === 'yaml'
  const aligned = computeLineDiff(leftLines, rightLines, {
    ignoreLineEnding: ignoreLineEnding.value,
    ignoreWhitespace: ignoreWhitespace.value,
    isYaml,
  })
  alignedLines.value = aligned

  if (diffMode.value === 'semantic' && canSemanticDiff.value) applySemanticDiff(aligned, leftLines, rightLines)
  else {
    semanticOrderDiffs.value = []
    displayLines.value = aligned
  }

  diffStats.value = countDiffs(displayLines.value)
  const snapshot = `${leftOriginalContent.value}|${rightOriginalContent.value}`
  if (!originalDiffList.value.length || originalDiffSnapshot.value !== snapshot) {
    originalDiffList.value = buildDiffList(aligned)
    originalDiffSnapshot.value = snapshot
  }
  checkSyntax()
}

function buildDiffList(rows: AlignedRow[]): DiffListItem[] {
  return rows.flatMap((row, index) => {
    if (row.type === 'equal') return []
    const preview = row.leftLine?.content ?? row.rightLine?.content ?? ''
    return [{
      type: row.type,
      lineIndex: index,
      lineDisplay: row.leftLine?.number ?? row.rightLine?.number ?? '?',
      preview: preview.substring(0, 60),
    }]
  })
}

function applySemanticDiff(aligned: AlignedRow[], _leftLines: string[], _rightLines: string[]): void {
  if (leftFileType.value !== 'json' || rightFileType.value !== 'json') {
    semanticOrderDiffs.value = []
    displayLines.value = aligned
    return
  }

  try {
    const leftObject: unknown = JSON.parse(leftContent.value)
    const rightObject: unknown = JSON.parse(rightContent.value)
    const semanticDiffs = deepCompare(leftObject, rightObject)
    const orderDiffs = detectKeyOrderDiff(leftObject, rightObject)
    semanticOrderDiffs.value = orderDiffs
    displayLines.value = aligned.map((row) => {
      const nextRow: AlignedRow = { ...row }
      if (row.type === 'equal' || !row.leftLine || !row.rightLine) return nextRow
      const leftTrimmed = row.leftLine.content.trim()
      const rightTrimmed = row.rightLine.content.trim()
      const orderDiff = orderDiffs.find((item) => {
        const keyPattern = `"${item.key}"`
        return leftTrimmed.includes(keyPattern) || rightTrimmed.includes(keyPattern)
      })
      if (!orderDiff) return nextRow
      nextRow.semanticOrderDiff = orderDiff
      const hasValueDifference = semanticDiffs.some((item) => item.path.includes(orderDiff.key))
      if (!hasValueDifference) nextRow.type = 'equal'
      return nextRow
    })
  } catch {
    semanticOrderDiffs.value = []
    displayLines.value = aligned
  }
}

function checkSyntax(): void {
  syntaxStatus.left = ''
  syntaxStatus.right = ''
  if (leftContent.value && leftFileType.value === 'json') {
    const result = validateJson(leftContent.value)
    if (!result.valid) syntaxStatus.left = result.error
  } else if (leftContent.value && leftFileType.value === 'yaml') {
    const result = validateYaml(leftContent.value)
    if (!result.valid) syntaxStatus.left = result.error
  }
  if (rightContent.value && rightFileType.value === 'json') {
    const result = validateJson(rightContent.value)
    if (!result.valid) syntaxStatus.right = result.error
  } else if (rightContent.value && rightFileType.value === 'yaml') {
    const result = validateYaml(rightContent.value)
    if (!result.valid) syntaxStatus.right = result.error
  }
}

function leftCharSegments(row: AlignedRow): CharDiffSegment[] {
  return row.charDiffs?.filter((segment) => segment.type === 'equal' || segment.type === 'removed') ?? []
}

function rightCharSegments(row: AlignedRow): CharDiffSegment[] {
  return row.charDiffs?.filter((segment) => segment.type === 'equal' || segment.type === 'added') ?? []
}

function charSegmentClass(segment: CharDiffSegment, side: FileSide): string {
  if (segment.type === 'equal') return 'char-equal'
  if (side === 'left' && segment.type === 'removed') return 'char-removed'
  if (side === 'right' && segment.type === 'added') return 'char-added'
  return ''
}

function lineContentClass(row: AlignedRow, side: FileSide): string[] {
  const classes: string[] = []
  if (row.type === 'added') classes.push(side === 'left' ? 'line-added' : 'line-placeholder')
  else if (row.type === 'deleted') classes.push(side === 'left' ? 'line-placeholder' : 'line-deleted')
  else if (row.type === 'modified') classes.push('line-modified')
  return classes
}

function rowClasses(row: AlignedRow, index: number): string[] {
  return [
    `diff-row-${row.type}`,
    ...(highlightRowIdx.value === index ? ['diff-row-highlight'] : []),
    ...(row.semanticOrderDiff && diffMode.value === 'semantic' ? ['diff-row-semantic-order'] : []),
    ...(semanticFlashIdx.value === index ? ['diff-row-semantic-flash'] : []),
  ]
}

function semanticTooltip(orderDiff: KeyOrderDiff): string {
  return `右侧第 ${orderDiff.rightPosition} 行 → 参照第 ${orderDiff.targetPosition} 行，点击可重排`
}

function maskLine(text: string): string {
  return maskEnabled.value ? maskSensitiveContent(text) : text
}

function copyLineToRight(index: number): void {
  const row = displayLines.value[index]
  if (!row?.leftLine) return
  pushUndo()
  const rightLines = splitLines(rightContent.value)
  rightLines.splice(findRightInsertPosition(index), 0, row.leftLine.content)
  rightContent.value = joinLines(rightLines, rightLineEnding.value || 'LF')
  addChangeLog('copy-line', index, `← ${row.leftLine.content.substring(0, 40)}`)
  flashRow(index)
}

function replaceRightLine(index: number): void {
  const row = displayLines.value[index]
  if (!row?.leftLine || !row.rightLine) return
  pushUndo()
  const rightLines = splitLines(rightContent.value)
  const lineIndex = row.rightLine.number - 1
  if (lineIndex >= 0 && lineIndex < rightLines.length) {
    rightLines[lineIndex] = row.leftLine.content
    rightContent.value = joinLines(rightLines, rightLineEnding.value || 'LF')
  }
  addChangeLog('copy-line', index, `${row.leftLine.content.substring(0, 40)} → 覆盖右侧第 ${row.rightLine.number} 行`)
  flashRow(index)
}

function deleteRightLine(index: number): void {
  const row = displayLines.value[index]
  if (!row?.rightLine) return
  pushUndo()
  const rightLines = splitLines(rightContent.value)
  const lineIndex = row.rightLine.number - 1
  if (lineIndex >= 0 && lineIndex < rightLines.length) {
    const [deleted = ''] = rightLines.splice(lineIndex, 1)
    rightContent.value = joinLines(rightLines, rightLineEnding.value || 'LF')
    addChangeLog('delete-line', index, `删除：${deleted.substring(0, 40)}`)
  }
  flashRow(index)
}

function fragmentReplace(index: number, row: AlignedRow, segmentIndex: number): void {
  if (!row.charDiffs || !row.rightLine) return
  const targetSegment = rightCharSegments(row)[segmentIndex]
  if (!targetSegment || targetSegment.type !== 'added') return

  let corresponding: CharDiffSegment | null = null
  let rightOnlyIndex = 0
  for (let i = 0; i < row.charDiffs.length; i++) {
    const segment = row.charDiffs[i]
    if (segment.type === 'equal' || segment.type === 'added') {
      if (rightOnlyIndex === segmentIndex) {
        if (segment.type === 'added' && i > 0 && row.charDiffs[i - 1].type === 'removed') {
          corresponding = row.charDiffs[i - 1]
        }
        break
      }
      rightOnlyIndex++
    }
  }

  const rightLines = splitLines(rightContent.value)
  const lineIndex = row.rightLine.number - 1
  if (lineIndex < 0 || lineIndex >= rightLines.length) return
  const position = rightLines[lineIndex].indexOf(targetSegment.value)
  if (position === -1) return
  pushUndo()
  const replacement = corresponding?.value ?? ''
  const currentLine = rightLines[lineIndex]
  rightLines[lineIndex] = currentLine.substring(0, position) + replacement + currentLine.substring(position + targetSegment.value.length)
  rightContent.value = joinLines(rightLines, rightLineEnding.value || 'LF')
  addChangeLog('copy-fragment', index, `"${targetSegment.value}" → "${replacement}"`)
  flashRow(index)
}

function reorderSemanticLine(index: number, orderDiff: KeyOrderDiff | undefined): void {
  if (!orderDiff || leftFileType.value !== 'json') return
  try {
    const leftObject: unknown = JSON.parse(leftContent.value)
    const rightObject: unknown = JSON.parse(rightContent.value)
    pushUndo()
    rightContent.value = JSON.stringify(reorderByReference(leftObject, rightObject), null, 2)
    addChangeLog('reorder', index, '按参照文件键序重排')
    semanticFlashIdx.value = index
    if (semanticFlashTimer) clearTimeout(semanticFlashTimer)
    semanticFlashTimer = setTimeout(() => { semanticFlashIdx.value = -1 }, 1500)
  } catch (error) {
    ElMessage.error(`重排失败：${error instanceof Error ? error.message : '未知错误'}`)
  }
}

function startEditLine(index: number): void {
  const row = displayLines.value[index]
  if (!row) return
  editingLineIdx.value = index
  editBuffer.value = row.rightLine?.content ?? ''
  focusLineEditor()
}

function startAddLine(index: number): void {
  editingLineIdx.value = index
  editBuffer.value = ''
  focusLineEditor()
}

function focusLineEditor(): void {
  nextTick(() => {
    const editor = document.querySelector<HTMLInputElement>('.line-editor')
    editor?.focus()
  })
}

function onLineEdit(event: Event): void {
  editBuffer.value = (event.target as HTMLInputElement).value
}

function finishEditLine(): void {
  if (editingLineIdx.value < 0) return
  const index = editingLineIdx.value
  const row = displayLines.value[index]
  const nextValue = editBuffer.value
  if (row?.rightLine) {
    const oldValue = row.rightLine.content
    if (nextValue !== oldValue) {
      pushUndo()
      const rightLines = splitLines(rightContent.value)
      const lineIndex = row.rightLine.number - 1
      if (lineIndex >= 0 && lineIndex < rightLines.length) {
        rightLines[lineIndex] = nextValue
        rightContent.value = joinLines(rightLines, rightLineEnding.value || 'LF')
        addChangeLog('manual-edit', index, `行 ${row.rightLine.number}："${oldValue.substring(0, 20)}" → "${nextValue.substring(0, 20)}"`)
      }
    }
  } else if (nextValue) {
    pushUndo()
    const rightLines = splitLines(rightContent.value)
    rightLines.splice(findRightInsertPosition(index), 0, nextValue)
    rightContent.value = joinLines(rightLines, rightLineEnding.value || 'LF')
    addChangeLog('add-line', index, `新增："${nextValue.substring(0, 40)}"`)
  }
  editingLineIdx.value = -1
  editBuffer.value = ''
}

function cancelEditLine(): void {
  editingLineIdx.value = -1
  editBuffer.value = ''
}

function pushUndo(): void {
  undoStack.value.push(rightContent.value)
  if (undoStack.value.length > maxUndoSteps) undoStack.value.shift()
}

function undo(): void {
  const previous = undoStack.value.pop()
  if (previous === undefined) return
  rightContent.value = previous
  ElMessage.info('已撤销')
}

async function reloadRight(): Promise<void> {
  try {
    await ElMessageBox.confirm('是否放弃所有修改，重新加载右侧原始文件？', '确认重新加载', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }
  rightContent.value = rightOriginalContent.value
  undoStack.value = []
  changeLog.value = []
  ElMessage.success('已重新加载')
}

async function clearComparison(): Promise<void> {
  try {
    await ElMessageBox.confirm('是否清空当前文件、比对结果和所有修改？此操作无法撤销。', '确认清空', {
      confirmButtonText: '清空',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }

  if (recomputeTimer) clearTimeout(recomputeTimer)
  if (flashTimer) clearTimeout(flashTimer)
  if (semanticFlashTimer) clearTimeout(semanticFlashTimer)
  leftContent.value = ''
  rightContent.value = ''
  leftOriginalContent.value = ''
  rightOriginalContent.value = ''
  leftFileName.value = ''
  rightFileName.value = ''
  leftFileSize.value = 0
  rightFileSize.value = 0
  diffMode.value = 'line'
  ignoreLineEnding.value = false
  ignoreWhitespace.value = false
  maskEnabled.value = false
  alignedLines.value = []
  displayLines.value = []
  diffStats.value = { added: 0, deleted: 0, modified: 0, equal: 0 }
  syntaxStatus.left = ''
  syntaxStatus.right = ''
  semanticOrderDiffs.value = []
  semanticFlashIdx.value = -1
  undoStack.value = []
  changeLog.value = []
  originalDiffList.value = []
  originalDiffSnapshot.value = ''
  editingLineIdx.value = -1
  editBuffer.value = ''
  isLargeFileMode.value = false
  highlightRowIdx.value = -1
  visibleStart.value = 0
  visibleCount.value = 30
  currentDiffIdx.value = -1
  summaryCollapsed.value = true
  leftDropActive.value = false
  rightDropActive.value = false
  viewportDropSide.value = ''
  saveDialogVisible.value = false
  saveMode.value = 'new'
  saveNewName.value = ''
  ElMessage.success('已清空，可重新选择文件开始比对')
}

function showSaveDialog(): void {
  saveNewName.value = generateNewFileName(rightFileName.value)
  saveMode.value = 'new'
  saveDialogVisible.value = true
}

function doSave(): void {
  const fileName = saveMode.value === 'new' ? saveNewName.value.trim() : rightFileName.value
  if (!fileName) {
    ElMessage.error('请输入文件名')
    return
  }
  const blob = new Blob([rightContent.value], { type: 'text/plain;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = fileName
  link.style.display = 'none'
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(url)
  saveDialogVisible.value = false
  ElMessage.success(`文件已保存：${fileName}`)
  if (saveMode.value === 'overwrite') {
    rightOriginalContent.value = rightContent.value
    undoStack.value = []
  }
}

function onViewportScroll(): void {
  if (!viewport.value) return
  const rowHeight = 24
  visibleStart.value = Math.floor(viewport.value.scrollTop / rowHeight)
  visibleCount.value = Math.max(1, Math.ceil(viewport.value.clientHeight / rowHeight))
}

function scrollToLine(lineIndex: number): void {
  if (!viewport.value || !displayLines.value.length) return
  const safeIndex = Math.max(0, Math.min(lineIndex, displayLines.value.length - 1))
  viewport.value.scrollTop = safeIndex * 24
  flashRow(safeIndex)
}

function navigateDiff(direction: -1 | 1): void {
  const indices = diffIndices.value
  if (!indices.length) return
  if (direction > 0) {
    currentDiffIdx.value = indices.find((index) => index > currentDiffIdx.value) ?? indices[0]
  } else {
    const previous = [...indices].reverse().find((index) => index < currentDiffIdx.value)
    currentDiffIdx.value = previous ?? indices[indices.length - 1]
  }
  scrollToLine(currentDiffIdx.value)
}

function findRightInsertPosition(displayIndex: number): number {
  for (let index = displayIndex - 1; index >= 0; index--) {
    const row = displayLines.value[index]
    if (row?.rightLine) return row.rightLine.number
  }
  return 0
}

function flashRow(index: number): void {
  highlightRowIdx.value = index
  if (flashTimer) clearTimeout(flashTimer)
  flashTimer = setTimeout(() => { highlightRowIdx.value = -1 }, 800)
}

function addChangeLog(action: string, lineIndex: number, detail: string): void {
  const row = displayLines.value[lineIndex]
  changeLog.value.push({
    action,
    lineIndex,
    lineDisplay: row?.leftLine?.number ?? row?.rightLine?.number ?? '?',
    detail,
    timestamp: new Date().toLocaleTimeString(),
  })
}

function clearChangeLog(): void {
  changeLog.value = []
}

function onSummaryToggle(collapsed: boolean): void {
  summaryCollapsed.value = collapsed
}

function handleDiffModeChange(): void {
  recompute()
  if (diffMode.value === 'semantic') ElMessage.info('已切换到语义比对模式')
}

function handleGlobalKeydown(event: KeyboardEvent): void {
  if (!event.ctrlKey) return
  if (event.key.toLowerCase() === 's') {
    event.preventDefault()
    if (rightContent.value) showSaveDialog()
  }
  if (event.key.toLowerCase() === 'z') {
    event.preventDefault()
    undo()
  }
}

onMounted(() => document.addEventListener('keydown', handleGlobalKeydown))
onBeforeUnmount(() => {
  document.removeEventListener('keydown', handleGlobalKeydown)
  if (recomputeTimer) clearTimeout(recomputeTimer)
  if (flashTimer) clearTimeout(flashTimer)
  if (semanticFlashTimer) clearTimeout(semanticFlashTimer)
})
</script>

<style scoped>
.comparison-shell {
  overflow: hidden;
  background: var(--color-card);
  border: 1px solid var(--color-border);
  border-radius: 14px;
  box-shadow: 0 12px 32px rgba(15, 23, 42, 0.06);
}

.comparison-toolbar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  justify-content: space-between;
  min-height: 60px;
  padding: 10px 16px;
  border-bottom: 1px solid var(--color-border);
}

.toolbar-group {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.toolbar-actions {
  margin-left: auto;
}

.comparison-body {
  position: relative;
  display: flex;
  min-height: 620px;
  max-height: calc(100vh - 250px);
  background: #f8fafc;
}

.file-loader-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
  width: 100%;
  padding: 20px;
}

.file-loader {
  display: flex;
  min-height: 520px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  padding: 24px;
  color: var(--color-muted-foreground);
  font: inherit;
  text-align: center;
  background: #fff;
  border: 1px dashed #cbd5e1;
  border-radius: 12px;
  cursor: pointer;
  transition: border-color 0.2s, background 0.2s, transform 0.2s;
}

.file-loader:hover,
.file-loader.drop-active {
  background: #f0f7ff;
  border-color: var(--el-color-primary);
  transform: translateY(-1px);
}

.upload-icon {
  color: #94a3b8;
  font-size: 44px;
}

.loaded-icon {
  color: var(--el-color-success);
  font-size: 40px;
}

.loaded-title {
  color: var(--color-primary);
  font-size: 17px;
  font-weight: 700;
}

.loaded-filename {
  max-width: 100%;
  overflow: hidden;
  color: #334155;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.loaded-meta,
.drop-sub {
  color: var(--color-muted-foreground);
  font-size: 13px;
}

.diff-viewport {
  flex: 1;
  min-width: 0;
  overflow: auto;
  outline: none;
  background: #fff;
}

.sticky-header-row,
.diff-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 44px minmax(0, 1fr);
  min-width: 900px;
}

.sticky-header-row {
  position: sticky;
  z-index: 3;
  top: 0;
  min-height: 42px;
  background: #f8fafc;
  border-bottom: 1px solid var(--color-border);
}

.file-heading,
.gutter-heading {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  padding: 8px 12px;
  color: #64748b;
  font-size: 12px;
  border-right: 1px solid var(--color-border);
}

.gutter-heading {
  justify-content: center;
  padding: 0;
}

.file-label {
  color: #334155;
  font-weight: 700;
  white-space: nowrap;
}

.file-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.diff-row {
  min-height: 24px;
  border-bottom: 1px solid #f1f5f9;
  font: 12px/24px 'Cascadia Code', Consolas, Monaco, monospace;
}

.line-cell {
  display: grid;
  grid-template-columns: 52px minmax(0, 1fr);
  min-width: 0;
}

.line-number {
  padding: 0 8px;
  color: #94a3b8;
  text-align: right;
  user-select: none;
  background: #f8fafc;
  border-right: 1px solid #e2e8f0;
}

.line-content {
  min-width: 0;
  padding: 0 10px;
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}

.editable-line {
  position: relative;
  cursor: text;
}

.line-added,
.diff-row-added .line-number {
  background: #ecfdf3;
}

.line-deleted,
.diff-row-deleted .line-number {
  background: #fff1f2;
}

.line-modified,
.diff-row-modified .line-number {
  background: #fff7e6;
}

.line-placeholder {
  color: transparent;
  background: #f8fafc;
}

.placeholder-line {
  color: #cbd5e1;
  user-select: none;
}

.editable-placeholder {
  display: inline-block;
  min-width: 110px;
  color: #94a3b8;
  font-family: inherit;
  font-size: 11px;
}

.char-added {
  background: #bbf7d0;
  color: #14532d;
}

.char-removed {
  background: #fecdd3;
  color: #881337;
  text-decoration: line-through;
}

.gutter-cell {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 2px;
  background: #f8fafc;
  border-right: 1px solid #e2e8f0;
  border-left: 1px solid #e2e8f0;
}

.diff-indicator {
  position: absolute;
  left: 2px;
  width: 3px;
  height: 14px;
  border-radius: 2px;
}

.indicator-added { background: #22c55e; }
.indicator-deleted { background: #ef4444; }
.indicator-modified { background: #f59e0b; }

.gutter-button,
.delete-line-button {
  display: inline-flex;
  width: 20px;
  height: 20px;
  align-items: center;
  justify-content: center;
  padding: 0;
  color: #64748b;
  background: #fff;
  border: 1px solid #cbd5e1;
  border-radius: 4px;
  cursor: pointer;
}

.gutter-button:hover,
.delete-line-button:hover {
  color: var(--el-color-primary);
  border-color: var(--el-color-primary);
}

.delete-line-button {
  position: absolute;
  z-index: 1;
  top: 2px;
  right: 4px;
  color: #ef4444;
}

.line-editor {
  width: 100%;
  min-width: 180px;
  padding: 0 4px;
  color: #1e293b;
  font: inherit;
  line-height: 22px;
  background: #fff;
  border: 1px solid var(--el-color-primary);
  border-radius: 3px;
  outline: none;
}

.diff-row-highlight {
  box-shadow: inset 0 0 0 1px #60a5fa;
}

.diff-row-semantic-order {
  box-shadow: inset 0 -1px 0 #a78bfa;
}

.diff-row-semantic-flash {
  animation: semantic-flash 0.6s ease-in-out 2;
}

@keyframes semantic-flash {
  50% { background-color: #ede9fe; }
}

.drop-overlay {
  position: absolute;
  z-index: 5;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(239, 246, 255, 0.86);
  backdrop-filter: blur(2px);
  pointer-events: none;
}

.drop-overlay-card {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 14px 18px;
  color: var(--el-color-primary);
  font-weight: 700;
  background: #fff;
  border: 1px solid #bfdbfe;
  border-radius: 10px;
  box-shadow: 0 12px 30px rgba(37, 99, 235, 0.16);
}

.hidden-input {
  display: none;
}

.save-form {
  margin-top: 18px;
}

@media (max-width: 900px) {
  .comparison-body {
    max-height: none;
  }

  .file-loader-grid {
    grid-template-columns: 1fr;
  }

  .file-loader {
    min-height: 260px;
  }

  .toolbar-actions {
    margin-left: 0;
  }
}
</style>
