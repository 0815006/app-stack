<template>
  <div class="tool-page xmind-page">
    <header class="tool-hero">
      <div>
        <span class="tool-eyebrow">XMIND EDITOR</span>
        <h1 class="tool-title">XMind 编辑器</h1>
        <p class="tool-description">
          在线创建、编辑并保存 XMind 文件。节点内容与结构保存在浏览器和服务端之间同步处理，原文件样式会在保存时按轻量格式重建。
        </p>
      </div>
      <span class="tool-meta">支持 .xmind · 登录后使用 · 文件按用户隔离存储</span>
    </header>

    <div class="xmind-workspace">
      <XmindFileList
        :files="fileList"
        :selected-name="selectedFile?.fileName ?? ''"
        :loading="listLoading"
        :uploading="uploading"
        :creating="creating"
        :deleting-name="deletingName"
        @select="selectFile"
        @upload="handleUpload"
        @create="handleCreate"
        @refresh="refreshFileList()"
        @download="handleDownload"
        @delete="handleDelete"
      />

      <section
        ref="editorPanel"
        :class="['xmind-editor', { fullscreen: isFullscreen }]"
        aria-label="XMind 编辑区"
      >
        <div class="editor-heading">
          <div class="editor-file-title">
            <span class="editor-file-icon" aria-hidden="true">
              <el-icon><Share /></el-icon>
            </span>
            <div>
              <h2 :title="selectedFile?.fileName">{{ selectedFile?.fileName || '选择一个文件开始编辑' }}</h2>
              <p v-if="selectedFile">
                {{ formatSize(selectedFile.fileSize) }} · 更新于 {{ formatTime(selectedFile.updateTime) }}
              </p>
              <p v-else>从左侧上传、新建或选择已有导图</p>
            </div>
          </div>
          <el-tag v-if="editorReady" type="success" effect="plain" size="small">编辑中</el-tag>
        </div>

        <XmindToolbar
          :ready="editorReady"
          :saving="saving"
          :zoom-percent="zoomPercent"
          :fullscreen="isFullscreen"
          @add-child="runCommand('INSERT_CHILD_NODE')"
          @add-sibling="runCommand('INSERT_NODE')"
          @remove="runCommand('REMOVE_NODE')"
          @undo="runCommand('BACK')"
          @redo="runCommand('FORWARD')"
          @zoom-in="zoomIn"
          @zoom-out="zoomOut"
          @fit="fitView"
          @reset="resetView"
          @save="saveCurrentFile"
          @toggle-fullscreen="toggleFullscreen"
        />

        <div class="editor-body">
          <div v-if="!selectedFile" class="editor-empty">
            <el-icon aria-hidden="true"><Share /></el-icon>
            <strong>还没有打开导图</strong>
            <span>上传一个 .xmind 文件，或新建空白文件后开始编辑</span>
          </div>
          <div v-else v-loading="previewLoading" class="canvas-shell">
            <div ref="canvasContainer" class="mind-map-canvas" />
            <p v-if="editorReady" class="canvas-tip">
              双击节点编辑文字 · Tab 添加子节点 · Enter 添加同级节点 · 拖动空白处平移画布
            </p>
          </div>
        </div>

        <XmindExportBar
          :disabled="!editorReady"
          :busy="exportingFormat !== ''"
          @export="exportMap"
        />
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref, shallowRef } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Share } from '@element-plus/icons-vue'
import MindMap from 'simple-mind-map'
import Export from 'simple-mind-map/src/plugins/Export.js'
import ExportPDF from 'simple-mind-map/src/plugins/ExportPDF.js'
import ExportXMind from 'simple-mind-map/src/plugins/ExportXMind.js'
import KeyboardNavigation from 'simple-mind-map/src/plugins/KeyboardNavigation.js'
import Drag from 'simple-mind-map/src/plugins/Drag.js'
import Select from 'simple-mind-map/src/plugins/Select.js'
import XmindExportBar from '@/components/xmind/XmindExportBar.vue'
import XmindFileList from '@/components/xmind/XmindFileList.vue'
import XmindToolbar from '@/components/xmind/XmindToolbar.vue'
import {
  createXmindFile,
  deleteXmindFile,
  listXmindFiles,
  loadXmindBlob,
  saveXmindFile,
  uploadXmindFile,
} from '@/api/xmind'
import type { XmindFileInfo } from '@/api/xmind'
import { exportXmindBlob, normalizeMindMapTree, parseXmind } from '@/utils/xmind'

MindMap.usePlugin(Export)
  .usePlugin(ExportPDF)
  .usePlugin(ExportXMind)
  .usePlugin(Select)
  .usePlugin(Drag)
  .usePlugin(KeyboardNavigation)

const MAX_FILE_SIZE = 20 * 1024 * 1024
const INVALID_NAME_PATTERN = /[\\/:*?"<>|]/

const canvasContainer = ref<HTMLElement | null>(null)
const editorPanel = ref<HTMLElement | null>(null)
const fileList = ref<XmindFileInfo[]>([])
const selectedFile = ref<XmindFileInfo | null>(null)
const listLoading = ref(false)
const previewLoading = ref(false)
const uploading = ref(false)
const creating = ref(false)
const saving = ref(false)
const deletingName = ref('')
const exportingFormat = ref('')
const editorReady = ref(false)
const isFullscreen = ref(false)
const zoomPercent = ref(100)
const mindMapInstance = shallowRef<MindMap | null>(null)

let loadSequence = 0

function handleScale(scale: unknown): void {
  if (typeof scale === 'number' && Number.isFinite(scale)) {
    zoomPercent.value = Math.max(10, Math.round(scale * 100))
  }
}

async function refreshFileList(selectName = ''): Promise<void> {
  listLoading.value = true
  try {
    const files = await listXmindFiles()
    fileList.value = files
    const currentName = selectName || selectedFile.value?.fileName || ''
    if (currentName) {
      const matched = files.find((file) => file.fileName === currentName) ?? null
      if (matched) {
        selectedFile.value = matched
      } else if (!selectName && selectedFile.value?.fileName === currentName) {
        clearSelectedFile()
      }
    }
  } catch {
    // 列表请求由统一请求拦截器提示错误。
  } finally {
    listLoading.value = false
  }
}

async function selectFile(file: XmindFileInfo): Promise<void> {
  if (selectedFile.value?.fileName === file.fileName && editorReady.value) {
    return
  }
  selectedFile.value = file
  await loadSelectedFile()
}

async function loadSelectedFile(): Promise<void> {
  const file = selectedFile.value
  if (!file) return
  const sequence = ++loadSequence
  destroyMindMap()
  previewLoading.value = true
  try {
    const blob = await loadXmindBlob(file.fileName)
    const tree = await parseXmind(blob)
    if (sequence !== loadSequence) return
    await nextTick()
    if (sequence !== loadSequence || !canvasContainer.value) return
    createMindMap(tree)
  } catch (error) {
    if (sequence !== loadSequence) return
    destroyMindMap()
    ElMessage.error(messageOf(error, '加载 XMind 文件失败'))
    if (errorCode(error) === 40410) {
      clearSelectedFile()
      await refreshFileList()
    }
  } finally {
    if (sequence === loadSequence) {
      previewLoading.value = false
    }
  }
}

function createMindMap(data: ReturnType<typeof normalizeMindMapTree>): void {
  if (!canvasContainer.value) return
  const instance = new MindMap({
    el: canvasContainer.value,
    data,
    fit: true,
    errorHandler: (code, error) => {
      console.error('思维导图渲染异常', code, error)
    },
  })
  instance.on('scale', handleScale)
  mindMapInstance.value = instance
  editorReady.value = true
  updateZoom()
}

function destroyMindMap(): void {
  const instance = mindMapInstance.value
  if (instance) {
    instance.off('scale', handleScale)
    instance.destroy()
  }
  mindMapInstance.value = null
  editorReady.value = false
  zoomPercent.value = 100
}

function clearSelectedFile(): void {
  loadSequence += 1
  destroyMindMap()
  selectedFile.value = null
}

async function handleUpload(file: File): Promise<void> {
  if (!file.name.toLowerCase().endsWith('.xmind')) {
    ElMessage.warning('仅支持上传 .xmind 文件')
    return
  }
  if (file.size > MAX_FILE_SIZE) {
    ElMessage.warning('文件大小不能超过 20MB')
    return
  }
  uploading.value = true
  try {
    const saved = await uploadXmindFile(file)
    await refreshFileList(saved.fileName)
    const uploaded = fileList.value.find((item) => item.fileName === saved.fileName)
    if (uploaded) {
      selectedFile.value = uploaded
      await loadSelectedFile()
    }
    ElMessage.success('上传成功')
  } catch (error) {
    ElMessage.error(messageOf(error, '上传失败'))
  } finally {
    uploading.value = false
  }
}

async function handleCreate(): Promise<void> {
  let fileName: string
  try {
    const result = await ElMessageBox.prompt('请输入文件名，无需填写 .xmind 扩展名', '新建 XMind', {
      confirmButtonText: '创建',
      cancelButtonText: '取消',
      inputPlaceholder: '例如：季度规划',
      inputValidator: (value: string) => {
        const name = value.trim()
        if (!name) return '文件名不能为空'
        if (name.length > 100) return '文件名不能超过 100 个字符'
        if (name.includes('..') || INVALID_NAME_PATTERN.test(name)) {
          return '文件名不能包含路径或非法字符'
        }
        return true
      },
    })
    fileName = result.value.trim()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error(messageOf(error, '无法新建文件'))
    }
    return
  }

  creating.value = true
  try {
    const saved = await createXmindFile(fileName)
    await refreshFileList(saved.fileName)
    const created = fileList.value.find((item) => item.fileName === saved.fileName)
    if (created) {
      selectedFile.value = created
      await loadSelectedFile()
    }
    ElMessage.success('文件已创建')
  } catch (error) {
    ElMessage.error(messageOf(error, '新建文件失败'))
  } finally {
    creating.value = false
  }
}

async function handleDownload(file: XmindFileInfo): Promise<void> {
  try {
    downloadBlob(await loadXmindBlob(file.fileName), file.fileName)
  } catch (error) {
    ElMessage.error(messageOf(error, '下载失败'))
    if (errorCode(error) === 40410) {
      await refreshFileList()
    }
  }
}

async function handleDelete(file: XmindFileInfo): Promise<void> {
  try {
    await ElMessageBox.confirm(`确定删除“${file.fileName}”吗？删除后无法恢复。`, '删除文件', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error(messageOf(error, '无法确认删除'))
    }
    return
  }

  deletingName.value = file.fileName
  try {
    await deleteXmindFile(file.fileName)
    if (selectedFile.value?.fileName === file.fileName) {
      clearSelectedFile()
    }
    await refreshFileList()
    ElMessage.success('文件已删除')
  } catch (error) {
    ElMessage.error(messageOf(error, '删除失败'))
    if (errorCode(error) === 40410) {
      if (selectedFile.value?.fileName === file.fileName) {
        clearSelectedFile()
      }
      await refreshFileList()
    }
  } finally {
    deletingName.value = ''
  }
}

function runCommand(command: string): void {
  const instance = mindMapInstance.value
  if (!instance) return
  instance.execCommand(command)
  updateZoom()
}

function zoomIn(): void {
  mindMapInstance.value?.view.enlarge()
  updateZoom()
}

function zoomOut(): void {
  mindMapInstance.value?.view.narrow()
  updateZoom()
}

function fitView(): void {
  mindMapInstance.value?.view.fit()
  updateZoom()
}

function resetView(): void {
  mindMapInstance.value?.view.reset()
  updateZoom()
}

function updateZoom(): void {
  const scale = mindMapInstance.value?.view.scale
  if (typeof scale === 'number') handleScale(scale)
}

async function toggleFullscreen(): Promise<void> {
  if (!editorReady.value) return
  isFullscreen.value = !isFullscreen.value
  await nextTick()
  mindMapInstance.value?.resize()
  mindMapInstance.value?.view.fit()
  updateZoom()
}

function handleKeydown(event: KeyboardEvent): void {
  if (event.key === 'Escape' && isFullscreen.value) {
    void toggleFullscreen()
  }
}

async function saveCurrentFile(): Promise<void> {
  const file = selectedFile.value
  const instance = mindMapInstance.value
  if (!file || !instance || saving.value) return
  saving.value = true
  try {
    const tree = normalizeMindMapTree(instance.getData())
    const blob = await exportXmindBlob(tree, baseNameOf(file.fileName))
    await saveXmindFile(file.fileName, blob)
    await refreshFileList(file.fileName)
    ElMessage.success('已保存到云端文件')
  } catch (error) {
    ElMessage.error(messageOf(error, '保存失败'))
    if (errorCode(error) === 40410) {
      clearSelectedFile()
      await refreshFileList()
    }
  } finally {
    saving.value = false
  }
}

async function exportMap(format: string): Promise<void> {
  const file = selectedFile.value
  const instance = mindMapInstance.value
  if (!file || !instance || exportingFormat.value) return
  exportingFormat.value = format
  try {
    const name = baseNameOf(file.fileName)
    let result: Blob | string | null
    if (format === 'xmind') {
      result = await exportXmindBlob(normalizeMindMapTree(instance.getData()), name)
    } else if (instance.doExport) {
      result = await instance.doExport.export(format, false, name)
    } else {
      throw new Error('导出组件未加载')
    }
    if (result === null) {
      throw new Error(`暂不支持导出 ${format.toUpperCase()}`)
    }
    const blob = await exportResultToBlob(result)
    downloadBlob(blob, `${name}.${format}`)
    ElMessage.success(`${format.toUpperCase()} 已开始下载`)
  } catch (error) {
    ElMessage.error(messageOf(error, '导出失败'))
  } finally {
    exportingFormat.value = ''
  }
}

function downloadBlob(blob: Blob, fileName: string): void {
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = fileName
  document.body.appendChild(anchor)
  anchor.click()
  anchor.remove()
  URL.revokeObjectURL(url)
}

async function exportResultToBlob(result: Blob | string): Promise<Blob> {
  if (result instanceof Blob) return result
  if (result.startsWith('data:')) {
    const response = await fetch(result)
    return response.blob()
  }
  return new Blob([result])
}

function baseNameOf(fileName: string): string {
  return fileName.replace(/\.xmind$/i, '')
}

function formatSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

function formatTime(value: string): string {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '时间未知'
  return new Intl.DateTimeFormat('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(date)
}

function messageOf(error: unknown, fallback: string): string {
  return error instanceof Error && error.message ? error.message : fallback
}

function errorCode(error: unknown): number | undefined {
  if (typeof error !== 'object' || error === null || !('code' in error)) return undefined
  return typeof error.code === 'number' ? error.code : undefined
}

onMounted(() => {
  document.addEventListener('keydown', handleKeydown)
  void refreshFileList()
})

onBeforeUnmount(() => {
  document.removeEventListener('keydown', handleKeydown)
  loadSequence += 1
  destroyMindMap()
})
</script>

<style scoped>
.xmind-workspace {
  display: grid;
  grid-template-columns: 310px minmax(0, 1fr);
  gap: 16px;
  min-height: 650px;
}

.xmind-editor {
  display: flex;
  flex-direction: column;
  min-width: 0;
  height: min(780px, calc(100vh - 220px));
  min-height: 650px;
  overflow: hidden;
  background: var(--color-card);
  border: 1px solid var(--color-border);
  border-radius: 14px;
  box-shadow: 0 12px 32px rgba(15, 23, 42, 0.06);
}

.xmind-editor.fullscreen {
  position: fixed;
  z-index: 2000;
  inset: 0;
  height: 100vh;
  min-height: 0;
  border: 0;
  border-radius: 0;
}

.editor-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-height: 66px;
  padding: 11px 16px;
  border-bottom: 1px solid var(--color-border);
}

.editor-file-title {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.editor-file-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: 0 0 auto;
  width: 38px;
  height: 38px;
  color: #2563eb;
  background: #dbeafe;
  border-radius: 10px;
}

.editor-file-title h2 {
  max-width: min(600px, 60vw);
  margin: 0 0 3px;
  overflow: hidden;
  color: var(--color-primary);
  font-size: 15px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.editor-file-title p {
  margin: 0;
  color: var(--color-muted-foreground);
  font-size: 11px;
}

.editor-body {
  position: relative;
  display: flex;
  flex: 1;
  min-height: 0;
  background: #f8fafc;
}

.editor-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  flex: 1;
  flex-direction: column;
  gap: 9px;
  padding: 28px;
  color: var(--color-muted-foreground);
  text-align: center;
}

.editor-empty .el-icon {
  color: #94a3b8;
  font-size: 42px;
}

.editor-empty strong {
  color: var(--color-secondary);
  font-size: 15px;
}

.editor-empty span {
  font-size: 12px;
}

.canvas-shell {
  position: relative;
  flex: 1;
  min-width: 0;
  min-height: 0;
}

.mind-map-canvas {
  width: 100%;
  height: 100%;
}

.canvas-tip {
  position: absolute;
  right: 14px;
  bottom: 10px;
  max-width: calc(100% - 28px);
  margin: 0;
  padding: 5px 9px;
  overflow: hidden;
  color: #64748b;
  font-size: 10px;
  text-overflow: ellipsis;
  white-space: nowrap;
  pointer-events: none;
  background: rgba(255, 255, 255, 0.9);
  border: 1px solid #e2e8f0;
  border-radius: 999px;
}

@media (max-width: 1100px) {
  .xmind-workspace {
    grid-template-columns: 1fr;
  }

  .xmind-workspace > :first-child {
    max-height: 330px;
  }

  .xmind-editor {
    height: 680px;
  }
}

@media (max-width: 640px) {
  .xmind-workspace {
    min-height: 0;
  }

  .xmind-editor {
    height: 620px;
    min-height: 620px;
  }

  .editor-heading {
    align-items: flex-start;
  }

  .editor-file-title h2 {
    max-width: 58vw;
  }
}
</style>
