<template>
  <div class="tool-page text-extract-page">
    <header class="tool-hero">
      <div>
        <span class="tool-eyebrow">DOCUMENT TEXT EXTRACT</span>
        <h1 class="tool-title">文本提取</h1>
        <p class="tool-description">
          上传 Word（.docx）或 Excel（.xlsx / .xls）文件，在浏览器本地转换为 JSON 或 Markdown，支持一键复制结果。
        </p>
      </div>
      <span class="tool-meta">登录后使用 · 文件按用户隔离存储</span>
    </header>

    <div class="extract-workspace">
      <aside class="tool-panel file-panel" aria-label="文件列表">
        <div class="tool-panel-header">
          <h2 class="tool-panel-title">
            <el-icon aria-hidden="true"><FolderOpened /></el-icon>
            文件列表
          </h2>
          <el-button type="primary" size="small" :loading="uploading" @click="triggerUpload">
            <el-icon aria-hidden="true"><UploadFilled /></el-icon>
            上传
          </el-button>
          <input
            ref="fileInput"
            class="hidden-input"
            type="file"
            accept=".docx,.xlsx,.xls"
            @change="handleFileSelect"
          />
        </div>

        <div v-loading="listLoading" class="tool-panel-body file-body">
          <div
            v-for="file in fileList"
            :key="file.fileName"
            :class="['file-item', { active: selectedFile?.fileName === file.fileName }]"
            @click="selectFile(file)"
          >
            <div class="file-icon" :class="file.fileType">
              <el-icon aria-hidden="true">
                <Grid v-if="file.fileType === 'excel'" />
                <Document v-else />
              </el-icon>
            </div>
            <div class="file-info">
              <div class="file-name" :title="file.originalName">{{ file.fileName }}</div>
              <div class="file-meta">
                <span>{{ formatFileSize(file.fileSize) }}</span>
                <span>{{ file.fileType === 'excel' ? 'Excel' : 'Word' }}</span>
                <span>{{ formatTime(file.createTime) }}</span>
              </div>
            </div>
            <el-button
              text
              type="danger"
              class="file-delete"
              :aria-label="`删除 ${file.fileName}`"
              @click.stop="handleDelete(file)"
            >
              <el-icon aria-hidden="true"><Delete /></el-icon>
            </el-button>
          </div>
          <div v-if="!listLoading && fileList.length === 0" class="tool-empty">
            <el-icon aria-hidden="true"><FolderOpened /></el-icon>
            <span>暂无文件，点击右上角上传</span>
          </div>
        </div>

        <div class="upload-hint">支持 .docx / .xlsx / .xls，单文件不超过 20MB</div>
      </aside>

      <section class="tool-panel result-panel" aria-label="提取结果">
        <div v-if="!selectedFile" class="tool-panel-body empty-wrap">
          <div class="tool-empty">
            <el-icon aria-hidden="true"><Document /></el-icon>
            <span>请在左侧选择一个文件</span>
          </div>
        </div>
        <template v-else>
          <div class="tool-panel-header">
            <h2 class="tool-panel-title file-title" :title="selectedFile.originalName">
              <el-icon aria-hidden="true">
                <Grid v-if="selectedFile.fileType === 'excel'" />
                <Document v-else />
              </el-icon>
              <span>{{ selectedFile.fileName }}</span>
            </h2>
            <div class="tool-actions">
              <el-button
                type="primary"
                size="small"
                :loading="converting && activeMode === 'json'"
                :disabled="converting"
                @click="convertToJson"
              >
                转成 JSON
              </el-button>
              <el-button
                type="success"
                size="small"
                :loading="converting && activeMode === 'markdown'"
                :disabled="converting"
                @click="convertToMarkdown"
              >
                转成 Markdown
              </el-button>
              <el-button
                type="warning"
                size="small"
                :disabled="!extractedContent"
                @click="copyContent"
              >
                <el-icon aria-hidden="true"><CopyDocument /></el-icon>
                复制
              </el-button>
              <el-button
                type="primary"
                plain
                size="small"
                :disabled="!extractedContent"
                @click="downloadContent"
              >
                <el-icon aria-hidden="true"><Download /></el-icon>
                {{ activeMode === 'json' ? '下载 .json' : '下载 .md' }}
              </el-button>
            </div>
          </div>

          <div class="tool-panel-body result-body">
            <div v-if="!extractedContent" class="tool-empty">
              <el-icon aria-hidden="true"><Document /></el-icon>
              <span>点击上方「转成 JSON」或「转成 Markdown」开始提取内容</span>
            </div>
            <div v-else class="result-display">
              <div class="result-header">
                <el-tag size="small" :type="activeMode === 'json' ? 'primary' : 'success'">
                  {{ activeMode === 'json' ? 'JSON' : 'Markdown' }}
                </el-tag>
                <span class="result-lines">{{ lineCount }} 行</span>
              </div>
              <div class="code-wrapper">
                <pre><code>{{ extractedContent }}</code></pre>
              </div>
            </div>
          </div>
        </template>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  CopyDocument,
  Delete,
  Document,
  Download,
  FolderOpened,
  Grid,
  UploadFilled,
} from '@element-plus/icons-vue'
import {
  deleteTextExtractFile,
  listTextExtractFiles,
  loadTextExtractBuffer,
  uploadTextExtractFile,
} from '@/api/text-extract'
import type { TextExtractFileInfo } from '@/api/text-extract'
import { excelToJson, excelToMarkdown, wordToJson, wordToMarkdown } from '@/utils/docExtract'
import copyToClipboard from '@/utils/clipboard'

const MAX_FILE_SIZE = 20 * 1024 * 1024
const ALLOWED_EXTENSIONS = ['.docx', '.xlsx', '.xls']

const fileInput = ref<HTMLInputElement | null>(null)
const fileList = ref<TextExtractFileInfo[]>([])
const selectedFile = ref<TextExtractFileInfo | null>(null)
const extractedContent = ref('')
const activeMode = ref<'json' | 'markdown' | ''>('')
const converting = ref(false)
const uploading = ref(false)
const listLoading = ref(false)
const rawBuffer = ref<ArrayBuffer | null>(null)

const lineCount = computed(() => (extractedContent.value ? extractedContent.value.split('\n').length : 0))

async function fetchFileList() {
  listLoading.value = true
  try {
    fileList.value = await listTextExtractFiles()
    if (selectedFile.value && !fileList.value.some((file) => file.fileName === selectedFile.value?.fileName)) {
      selectedFile.value = null
      extractedContent.value = ''
      activeMode.value = ''
      rawBuffer.value = null
    }
  } catch {
    // 请求拦截器已统一提示
  } finally {
    listLoading.value = false
  }
}

onMounted(fetchFileList)

function triggerUpload() {
  fileInput.value?.click()
}

async function handleFileSelect(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) {
    return
  }
  const lowerName = file.name.toLowerCase()
  if (!ALLOWED_EXTENSIONS.some((ext) => lowerName.endsWith(ext))) {
    ElMessage.warning('仅支持上传 Word (.docx) 和 Excel (.xlsx/.xls) 文件')
    input.value = ''
    return
  }
  if (file.size > MAX_FILE_SIZE) {
    ElMessage.warning('文件大小不能超过 20MB')
    input.value = ''
    return
  }
  uploading.value = true
  try {
    await uploadTextExtractFile(file)
    ElMessage.success('上传成功')
    await fetchFileList()
  } catch {
    // 请求拦截器已统一提示
  } finally {
    uploading.value = false
    input.value = ''
  }
}

function selectFile(file: TextExtractFileInfo) {
  if (selectedFile.value?.fileName === file.fileName) {
    return
  }
  selectedFile.value = file
  extractedContent.value = ''
  activeMode.value = ''
  rawBuffer.value = null
}

async function handleDelete(file: TextExtractFileInfo) {
  try {
    await ElMessageBox.confirm(`确定删除「${file.fileName}」吗？`, '提示', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await deleteTextExtractFile(file.fileName)
    ElMessage.success('删除成功')
    if (selectedFile.value?.fileName === file.fileName) {
      selectedFile.value = null
      extractedContent.value = ''
      activeMode.value = ''
      rawBuffer.value = null
    }
    await fetchFileList()
  } catch {
    // 请求拦截器已统一提示
  }
}

async function loadBuffer(): Promise<ArrayBuffer | null> {
  if (rawBuffer.value) {
    return rawBuffer.value
  }
  if (!selectedFile.value) {
    return null
  }
  try {
    rawBuffer.value = await loadTextExtractBuffer(selectedFile.value.fileName)
    return rawBuffer.value
  } catch (error) {
    const code = (error as Error & { code?: number }).code
    if (code === 40410) {
      ElMessage.warning('文件已不存在，已刷新列表')
      await fetchFileList()
    } else {
      ElMessage.error(error instanceof Error ? error.message : '加载文件失败')
    }
    return null
  }
}

async function convert(mode: 'json' | 'markdown') {
  if (!selectedFile.value) {
    ElMessage.warning('请先选择文件')
    return
  }
  converting.value = true
  activeMode.value = mode
  try {
    const buffer = await loadBuffer()
    if (!buffer) {
      return
    }
    const file = selectedFile.value
    if (file.fileType === 'excel') {
      extractedContent.value = mode === 'json' ? await excelToJson(buffer) : await excelToMarkdown(buffer)
    } else {
      extractedContent.value = mode === 'json'
        ? await wordToJson(buffer, file.fileName)
        : await wordToMarkdown(buffer)
    }
  } catch (error) {
    extractedContent.value = ''
    ElMessage.error('转换失败: ' + (error instanceof Error ? error.message : '未知错误'))
  } finally {
    converting.value = false
  }
}

function convertToJson() {
  return convert('json')
}

function convertToMarkdown() {
  return convert('markdown')
}

async function copyContent() {
  if (!extractedContent.value) {
    return
  }
  try {
    await copyToClipboard(extractedContent.value)
    ElMessage.success('复制成功')
  } catch {
    ElMessage.error('复制失败，请手动选择复制')
  }
}

function downloadContent() {
  if (!extractedContent.value) return
  const isJson = activeMode.value === 'json'
  const extension = isJson ? '.json' : '.md'
  const mimeType = isJson ? 'application/json;charset=utf-8' : 'text/markdown;charset=utf-8'
  const sourceName = selectedFile.value?.fileName || 'extract'
  const baseName = sourceName.replace(/\.[^.]+$/, '') || 'extract'
  const blob = new Blob([extractedContent.value], { type: mimeType })
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = `${baseName}${extension}`
  document.body.appendChild(anchor)
  anchor.click()
  anchor.remove()
  URL.revokeObjectURL(url)
  ElMessage.success(`已下载 ${baseName}${extension}`)
}

function formatFileSize(bytes: number): string {
  if (bytes == null) {
    return '-'
  }
  if (bytes < 1024) {
    return bytes + ' B'
  }
  if (bytes < 1024 * 1024) {
    return (bytes / 1024).toFixed(1) + ' KB'
  }
  return (bytes / (1024 * 1024)).toFixed(2) + ' MB'
}

function formatTime(value: string): string {
  if (!value) {
    return ''
  }
  return value.replace('T', ' ').slice(0, 16)
}
</script>

<style scoped>
.extract-workspace {
  display: grid;
  grid-template-columns: 320px minmax(0, 1fr);
  gap: 16px;
  align-items: stretch;
  height: min(780px, calc(100vh - 220px));
  min-height: 650px;
}

.file-panel,
.result-panel {
  min-height: 0;
}

.hidden-input {
  display: none;
}

.file-body {
  gap: 8px;
  overflow-y: auto;
}

.file-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border: 1px solid var(--color-border);
  border-radius: 10px;
  cursor: pointer;
  transition: border-color 0.2s ease, background 0.2s ease;
}

.file-item:hover {
  background: var(--color-background);
}

.file-item.active {
  background: var(--color-background);
  border-color: var(--color-accent);
}

.file-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  flex: 0 0 auto;
  font-size: 18px;
  color: var(--color-accent);
  background: var(--color-background);
  border-radius: 8px;
}

.file-icon.excel {
  color: var(--color-success);
}

.file-info {
  flex: 1;
  min-width: 0;
}

.file-name {
  overflow: hidden;
  color: var(--color-primary);
  font-size: 13px;
  font-weight: 600;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.file-meta {
  display: flex;
  gap: 8px;
  margin-top: 2px;
  color: var(--color-muted-foreground);
  font-size: 11px;
}

.file-delete {
  flex: 0 0 auto;
}

.upload-hint {
  padding: 10px 16px;
  color: var(--color-muted-foreground);
  font-size: 11px;
  text-align: center;
  border-top: 1px solid var(--color-border);
}

.empty-wrap,
.result-body {
  min-height: 0;
}

.result-body {
  display: flex;
  flex: 1;
  flex-direction: column;
  overflow: hidden;
}

.file-title span {
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.result-display {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
}

.result-header {
  display: flex;
  align-items: center;
  gap: 10px;
  padding-bottom: 10px;
  flex-shrink: 0;
}

.result-lines {
  color: var(--color-muted-foreground);
  font-size: 12px;
}

.code-wrapper {
  flex: 1;
  min-height: 0;
  padding: 16px;
  overflow: auto;
  background: var(--color-primary);
  border-radius: 10px;
}

.code-wrapper pre {
  margin: 0;
  color: #e2e8f0;
  font-family: Consolas, 'SFMono-Regular', Menlo, monospace;
  font-size: 13px;
  line-height: 1.65;
  white-space: pre-wrap;
  word-break: break-word;
}

.code-wrapper code {
  font-family: inherit;
}

@media (max-width: 980px) {
  .extract-workspace {
    grid-template-columns: 1fr;
    height: auto;
  }

  .file-panel {
    max-height: 340px;
  }

  .result-panel {
    height: 560px;
    max-height: 70vh;
  }
}
</style>
