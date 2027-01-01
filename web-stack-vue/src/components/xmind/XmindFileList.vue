<template>
  <aside class="xmind-files" aria-label="XMind 文件列表">
    <div class="files-header">
      <h2 class="files-title">
        <el-icon aria-hidden="true"><FolderOpened /></el-icon>
        我的文件
      </h2>
      <div class="files-actions">
        <el-tooltip content="刷新列表" placement="top">
          <el-button
            circle
            size="small"
            aria-label="刷新文件列表"
            :loading="loading"
            :disabled="loading"
            @click="emit('refresh')"
          >
            <el-icon aria-hidden="true"><Refresh /></el-icon>
          </el-button>
        </el-tooltip>
        <el-button
          size="small"
          :loading="uploading"
          :disabled="uploading || creating"
          @click="chooseFile"
        >
          <el-icon aria-hidden="true"><UploadFilled /></el-icon>
          上传
        </el-button>
        <el-button
          type="primary"
          size="small"
          :loading="creating"
          :disabled="creating || uploading"
          @click="emit('create')"
        >
          <el-icon aria-hidden="true"><Plus /></el-icon>
          新建
        </el-button>
      </div>
      <input
        ref="fileInput"
        class="file-input"
        type="file"
        accept=".xmind"
        @change="handleFileChange"
      />
    </div>

    <div v-loading="loading" class="files-body">
      <div v-if="files.length > 0" class="file-list">
        <div
          v-for="file in files"
          :key="file.fileName"
          :class="['file-row', { active: selectedName === file.fileName }]"
        >
          <button
            type="button"
            class="file-select"
            :aria-pressed="selectedName === file.fileName"
            @click="emit('select', file)"
          >
            <span class="file-mark" aria-hidden="true">
              <el-icon><Share /></el-icon>
            </span>
            <span class="file-copy">
              <span class="file-name" :title="file.fileName">{{ file.fileName }}</span>
              <span class="file-meta">{{ formatSize(file.fileSize) }} · {{ formatTime(file.updateTime) }}</span>
            </span>
          </button>
          <div class="row-actions">
            <el-button
              text
              circle
              size="small"
              :aria-label="`下载 ${file.fileName}`"
              @click="emit('download', file)"
            >
              <el-icon aria-hidden="true"><Download /></el-icon>
            </el-button>
            <el-button
              text
              circle
              size="small"
              type="danger"
              :loading="deletingName === file.fileName"
              :disabled="deletingName !== ''"
              :aria-label="`删除 ${file.fileName}`"
              @click="emit('delete', file)"
            >
              <el-icon aria-hidden="true"><Delete /></el-icon>
            </el-button>
          </div>
        </div>
      </div>

      <div v-else-if="!loading" class="files-empty">
        <el-icon aria-hidden="true"><FolderOpened /></el-icon>
        <strong>还没有 XMind 文件</strong>
        <span>上传已有文件，或新建一个空白导图</span>
      </div>
    </div>

    <p class="files-hint">支持 .xmind，单文件不超过 20MB</p>
  </aside>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import {
  Delete,
  Download,
  FolderOpened,
  Plus,
  Refresh,
  Share,
  UploadFilled,
} from '@element-plus/icons-vue'
import type { XmindFileInfo } from '@/api/xmind'

defineProps<{
  files: XmindFileInfo[]
  selectedName: string
  loading: boolean
  uploading: boolean
  creating: boolean
  deletingName: string
}>()

const emit = defineEmits<{
  select: [file: XmindFileInfo]
  upload: [file: File]
  create: []
  refresh: []
  download: [file: XmindFileInfo]
  delete: [file: XmindFileInfo]
}>()

const fileInput = ref<HTMLInputElement | null>(null)

function chooseFile(): void {
  fileInput.value?.click()
}

function handleFileChange(event: Event): void {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (file) {
    emit('upload', file)
  }
  input.value = ''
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
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(date)
}
</script>

<style scoped>
.xmind-files {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  overflow: hidden;
  background: var(--color-card);
  border: 1px solid var(--color-border);
  border-radius: 14px;
  box-shadow: 0 12px 32px rgba(15, 23, 42, 0.06);
}

.files-header {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  padding: 14px;
  border-bottom: 1px solid var(--color-border);
}

.files-title {
  display: flex;
  align-items: center;
  gap: 7px;
  margin: 0 auto 0 0;
  color: var(--color-primary);
  font-size: 15px;
}

.files-actions {
  display: flex;
  align-items: center;
  gap: 6px;
}

.file-input {
  display: none;
}

.files-body {
  position: relative;
  flex: 1;
  min-height: 360px;
  overflow: auto;
  padding: 10px;
}

.file-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.file-row {
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 4px;
  border: 1px solid var(--color-border);
  border-radius: 10px;
  transition: background-color 160ms ease, border-color 160ms ease;
}

.file-row:hover {
  background: var(--color-background);
}

.file-row.active {
  background: #eff6ff;
  border-color: var(--color-accent);
}

.file-select {
  display: flex;
  align-items: center;
  flex: 1;
  gap: 10px;
  min-width: 0;
  padding: 6px;
  color: inherit;
  text-align: left;
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: 8px;
}

.file-select:focus-visible {
  outline: 2px solid var(--color-accent);
  outline-offset: 1px;
}

.file-mark {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: 0 0 auto;
  width: 34px;
  height: 34px;
  color: #2563eb;
  background: #dbeafe;
  border-radius: 9px;
}

.file-copy {
  display: flex;
  flex-direction: column;
  min-width: 0;
  gap: 3px;
}

.file-name {
  overflow: hidden;
  color: var(--color-foreground);
  font-size: 13px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.file-meta {
  color: var(--color-muted-foreground);
  font-size: 11px;
}

.row-actions {
  display: flex;
  flex: 0 0 auto;
}

.files-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  flex-direction: column;
  gap: 8px;
  min-height: 330px;
  padding: 24px;
  color: var(--color-muted-foreground);
  text-align: center;
}

.files-empty .el-icon {
  color: #94a3b8;
  font-size: 34px;
}

.files-empty strong {
  color: var(--color-secondary);
  font-size: 14px;
}

.files-empty span {
  font-size: 12px;
  line-height: 1.6;
}

.files-hint {
  margin: 0;
  padding: 11px 14px;
  color: var(--color-muted-foreground);
  font-size: 11px;
  text-align: center;
  background: var(--color-background);
  border-top: 1px solid var(--color-border);
}
</style>
