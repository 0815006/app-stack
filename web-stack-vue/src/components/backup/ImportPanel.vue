<template>
  <section class="db-card">
    <header class="db-card-header">
      <div>
        <h2><el-icon><Upload /></el-icon> 导入 SQL</h2>
      </div>
      <el-tag type="warning" effect="plain">不覆盖</el-tag>
    </header>

    <div class="db-card-body">
      <div class="field-row">
        <div class="field-grow">
          <label>数据库连接</label>
          <div class="inline-control connection-control">
            <el-select v-model="connectionId" class="full-width" placeholder="请选择连接" @change="handleConnectionChange">
              <el-option v-for="item in connections" :key="item.id" :label="item.alias" :value="item.id" />
            </el-select>
            <el-tooltip :content="statusState === 'ok' ? '连接正常' : statusState === 'error' ? '连接失败' : statusState === 'checking' ? '检测中' : '未检测'" placement="top">
              <ConnectionStatusDot :state="statusState" />
            </el-tooltip>
          </div>
        </div>
        <div class="field-grow">
          <label>导入方式</label>
          <el-radio-group v-model="mode">
            <el-radio-button value="NEW_DATABASE">新建库</el-radio-button>
            <el-radio-button value="EXISTING_DATABASE">现有库</el-radio-button>
          </el-radio-group>
        </div>
      </div>

      <div class="field-block">
        <label>{{ mode === 'NEW_DATABASE' ? '新数据库名' : '目标数据库' }}</label>
        <el-input
          v-if="mode === 'NEW_DATABASE'"
          v-model="targetDbName"
          placeholder="输入新数据库名，例如 stack_import"
          autocomplete="off"
        />
        <div v-else class="inline-control">
          <el-select v-model="targetDbName" class="full-width" filterable placeholder="选择目标数据库">
            <el-option v-for="name in databases" :key="name" :label="name" :value="name" />
          </el-select>
          <el-tooltip content="刷新库列表">
            <el-button :icon="Refresh" :loading="loadingDatabases" circle aria-label="刷新库列表" @click="loadDatabases" />
          </el-tooltip>
        </div>
      </div>

      <div class="field-block">
        <label>SQL 文件</label>
        <el-upload
          v-model:file-list="fileList"
          action="#"
          drag
          multiple
          :auto-upload="false"
          accept=".sql,text/plain,application/sql"
          :on-change="handleFileChange"
          :on-remove="handleFileRemove"
        >
          <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
          <div class="el-upload__text">拖入 .sql 文件，或 <em>点击选择</em></div>
        </el-upload>
      </div>

      <div v-if="analysis" class="file-analysis">
        <div class="file-analysis-heading">
          <div>
            <strong>文件分析</strong>
            <span>已识别文件内的表和每张表的数据行数</span>
          </div>
          <div class="file-analysis-summary">
            <span><strong>{{ analysis.files.length }}</strong> 个文件</span>
            <span><strong>{{ analysisTableCount }}</strong> 张表</span>
            <span><strong>{{ analysis.totalRows.toLocaleString() }}</strong> 行数据</span>
          </div>
        </div>

        <div class="analysis-file-list">
          <article v-for="file in analysis.files" :key="file.fileName" class="analysis-file">
            <header class="analysis-file-header">
              <div class="analysis-file-name" :title="file.fileName">
                <el-icon aria-hidden="true"><Document /></el-icon>
                <span>{{ file.fileName }}</span>
              </div>
              <div class="analysis-file-meta">
                <span>{{ file.tables.length }} 张表</span>
                <span>{{ formatBytes(file.bytes) }}</span>
                <strong>{{ file.rowCount.toLocaleString() }} 行</strong>
              </div>
            </header>

            <div v-if="file.tables.length" class="analysis-table-list">
              <div v-for="table in file.tables" :key="table.table" class="analysis-table-row">
                <div class="analysis-table-name">
                  <el-icon aria-hidden="true"><Grid /></el-icon>
                  <span :title="table.table">{{ table.table }}</span>
                  <small :class="{ 'is-created': table.created }">
                    {{ table.created ? '建表' : '仅写入' }}
                  </small>
                </div>
                <span class="analysis-table-rows">
                  <strong>{{ table.rows.toLocaleString() }}</strong> 行
                </span>
              </div>
            </div>
            <div v-else class="analysis-file-empty">未识别到表名</div>
          </article>
        </div>
      </div>

      <el-alert
        v-if="importError"
        class="import-error"
        type="error"
        :closable="false"
        show-icon
        :title="importError"
      >
        <template #default>
          导入失败后如留下半成品，请前往
          <router-link class="error-link" to="/db-tools/migrate?tab=cleanup">数据库迁移比对 → 失败残留对象</router-link>
          检查和处理。
        </template>
      </el-alert>

      <div class="card-footer">
        <el-button :disabled="!files.length" :loading="analyzing" @click="analyze">分析数据量</el-button>
        <el-button type="primary" :icon="Upload" :disabled="!canImport || !ready" :loading="importing" @click="submitImport">
          开始导入
        </el-button>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { UploadFile, UploadUserFile } from 'element-plus'
import { Document, Grid, Refresh, Upload, UploadFilled } from '@element-plus/icons-vue'
import type { DbConnection } from '@/types/db'
import { listDatabases, testConnection } from '@/api/dbConnection'
import ConnectionStatusDot from '@/components/db/ConnectionStatusDot.vue'
import { analyzeSqlFiles, importSqlFiles } from '@/api/dbBackup'
import { useImportFileState } from './useImportFileState'

const props = defineProps<{ connections: DbConnection[] }>()
const emit = defineEmits<{ completed: [] }>()
const connectionId = ref('')
const mode = ref<'NEW_DATABASE' | 'EXISTING_DATABASE'>('NEW_DATABASE')
const targetDbName = ref('')
const databases = ref<string[]>([])
const { fileList, files, analysis, importError, syncFiles, handleFileRemove } = useImportFileState()
const loadingDatabases = ref(false)
const analyzing = ref(false)
const importing = ref(false)
const statusState = ref<'checking' | 'ok' | 'error' | 'unknown'>('unknown')

const canImport = computed(() => Boolean(connectionId.value && targetDbName.value.trim() && files.value.length))
const ready = computed(() => statusState.value === 'ok')
const analysisTableCount = computed(() => {
  if (!analysis.value) {
    return 0
  }
  return new Set(analysis.value.files.flatMap((file) => file.tables.map((table) => table.table))).size
})

watch(() => props.connections, (items) => {
  if (connectionId.value && !items.some((item) => item.id === connectionId.value)) {
    connectionId.value = ''
    void handleConnectionChange()
  }
}, { immediate: true })

watch(mode, async (value) => {
  targetDbName.value = ''
  if (value === 'EXISTING_DATABASE') {
    await loadDatabases()
  }
})

async function handleConnectionChange(): Promise<void> {
  targetDbName.value = ''
  await loadDatabases()
}

async function checkConnection(): Promise<void> {
  if (!connectionId.value) {
    statusState.value = 'unknown'
    return
  }
  statusState.value = 'checking'
  try {
    const result = await testConnection(connectionId.value)
    statusState.value = result.success ? 'ok' : 'error'
  } catch {
    statusState.value = 'error'
  }
}

async function loadDatabases(): Promise<void> {
  if (!connectionId.value) {
    databases.value = []
    statusState.value = 'unknown'
    return
  }
  await checkConnection()
  if (statusState.value !== 'ok') {
    databases.value = []
    return
  }
  loadingDatabases.value = true
  try {
    databases.value = await listDatabases(connectionId.value)
    if (mode.value === 'EXISTING_DATABASE' && !databases.value.includes(targetDbName.value)) {
      targetDbName.value = databases.value[0] || ''
    }
  } finally {
    loadingDatabases.value = false
  }
}

function handleFileChange(file: UploadFile, uploadFiles: UploadUserFile[]): void {
  const raw = file.raw
  if (!raw) {
    return
  }
  if (!raw.name.toLowerCase().endsWith('.sql')) {
    ElMessage.error('仅支持 .sql 文件')
    fileList.value = uploadFiles.filter((item) => item.uid !== file.uid)
    syncFiles(fileList.value)
    return
  }
  syncFiles(uploadFiles)
}

async function analyze(): Promise<void> {
  analyzing.value = true
  try {
    analysis.value = await analyzeSqlFiles(files.value)
  } finally {
    analyzing.value = false
  }
}

async function submitImport(): Promise<void> {
  importing.value = true
  importError.value = ''
  try {
    const result = await importSqlFiles({
      connectionId: connectionId.value,
      mode: mode.value,
      targetDbName: targetDbName.value.trim(),
      files: files.value,
    })
    ElMessage.success(`导入完成：${result.objects} 个对象，${result.rows.toLocaleString()} 行`)
    emit('completed')
  } catch (error) {
    importError.value = error instanceof Error ? error.message : '导入失败'
    emit('completed')
  } finally {
    importing.value = false
  }
}

function formatBytes(value: number): string {
  if (value < 1024) {
    return `${value} B`
  }
  if (value < 1024 * 1024) {
    return `${(value / 1024).toFixed(1)} KB`
  }
  return `${(value / 1024 / 1024).toFixed(1)} MB`
}
</script>

<style scoped>
.file-analysis {
  display: grid;
  gap: 12px;
  max-height: 360px;
  padding: 14px;
  overflow: auto;
  background: var(--color-background);
  border: 1px solid var(--color-border);
  border-radius: 10px;
}

.file-analysis-heading {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px 16px;
}

.file-analysis-heading > div:first-child {
  display: grid;
  gap: 2px;
}

.file-analysis-heading strong {
  color: var(--color-foreground);
}

.file-analysis-heading span {
  color: var(--color-muted-foreground);
  font-size: 12px;
}

.file-analysis-summary {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.file-analysis-summary span {
  padding: 3px 8px;
  color: var(--color-muted-foreground);
  background: var(--color-card);
  border: 1px solid var(--color-border);
  border-radius: 999px;
  white-space: nowrap;
}

.file-analysis-summary strong {
  color: var(--color-accent);
  font-variant-numeric: tabular-nums;
}

.analysis-file-list {
  display: grid;
  gap: 10px;
}

.analysis-file {
  overflow: hidden;
  background: var(--color-card);
  border: 1px solid var(--color-border);
  border-radius: 8px;
}

.analysis-file-header {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px 12px;
  padding: 9px 11px;
  background: color-mix(in srgb, var(--color-background) 70%, var(--color-card));
}

.analysis-file-name {
  display: flex;
  flex: 1 1 180px;
  align-items: center;
  min-width: 0;
  gap: 6px;
  color: var(--color-secondary);
  font-weight: 600;
}

.analysis-file-name span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.analysis-file-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--color-muted-foreground);
  font-size: 12px;
  white-space: nowrap;
}

.analysis-file-meta strong,
.analysis-table-rows strong {
  color: var(--color-accent);
  font-variant-numeric: tabular-nums;
}

.analysis-table-list {
  display: grid;
}

.analysis-table-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-height: 36px;
  padding: 7px 11px;
  border-top: 1px solid var(--color-border);
}

.analysis-table-name {
  display: flex;
  align-items: center;
  min-width: 0;
  gap: 7px;
  color: var(--color-secondary);
}

.analysis-table-name > span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.analysis-table-name small {
  flex-shrink: 0;
  padding: 1px 6px;
  color: var(--color-muted-foreground);
  font-size: 11px;
  line-height: 18px;
  border: 1px solid var(--color-border);
  border-radius: 4px;
}

.analysis-table-name small.is-created {
  color: var(--color-accent);
  border-color: currentColor;
}

.analysis-table-rows {
  flex-shrink: 0;
  color: var(--color-muted-foreground);
  font-size: 12px;
  white-space: nowrap;
}

.analysis-file-empty {
  padding: 12px;
  color: var(--color-muted-foreground);
  font-size: 12px;
  border-top: 1px solid var(--color-border);
}

@media (max-width: 520px) {
  .analysis-file-meta {
    flex-wrap: wrap;
  }

  .analysis-table-name small {
    display: none;
  }
}
</style>
