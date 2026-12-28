<template>
  <section class="db-card">
    <header class="db-card-header">
      <div>
        <h2><el-icon><Upload /></el-icon> 导入 SQL</h2>
        <p>仅支持 .sql 文件；目标表已存在时停止，不自动覆盖。</p>
      </div>
      <el-tag type="warning" effect="plain">不覆盖</el-tag>
    </header>

    <div class="db-card-body">
      <div class="field-row">
        <div class="field-grow">
          <label>数据库连接</label>
          <el-select v-model="connectionId" class="full-width" placeholder="请选择连接" @change="handleConnectionChange">
            <el-option v-for="item in connections" :key="item.id" :label="item.alias" :value="item.id" />
          </el-select>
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
          :on-remove="syncFiles"
        >
          <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
          <div class="el-upload__text">拖入 .sql 文件，或 <em>点击选择</em></div>
          <template #tip>
            <div class="el-upload__tip">文件内出现 DROP、TRUNCATE 或无 WHERE 的 DELETE/UPDATE 时整文件拒绝。</div>
          </template>
        </el-upload>
      </div>

      <div v-if="analysis" class="analysis-box">
        <strong>文件分析</strong>
        <span>共 {{ analysis.files.length }} 个文件，{{ analysis.totalInserts.toLocaleString() }} 条 INSERT</span>
        <div v-for="file in analysis.files" :key="file.fileName" class="analysis-row">
          <span>{{ file.fileName }}</span>
          <span>{{ file.tables.join('、') || '未识别表名' }}</span>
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
        <el-button type="primary" :icon="Upload" :disabled="!canImport" :loading="importing" @click="submitImport">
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
import { Refresh, Upload, UploadFilled } from '@element-plus/icons-vue'
import type { AnalyzeResponse, DbConnection } from '@/types/db'
import { listDatabases } from '@/api/dbConnection'
import { analyzeSqlFiles, importSqlFiles } from '@/api/dbBackup'

const props = defineProps<{ connections: DbConnection[] }>()
const emit = defineEmits<{ completed: [] }>()
const connectionId = ref('')
const mode = ref<'NEW_DATABASE' | 'EXISTING_DATABASE'>('NEW_DATABASE')
const targetDbName = ref('')
const databases = ref<string[]>([])
const fileList = ref<UploadUserFile[]>([])
const files = ref<File[]>([])
const analysis = ref<AnalyzeResponse | null>(null)
const importError = ref('')
const loadingDatabases = ref(false)
const analyzing = ref(false)
const importing = ref(false)

const canImport = computed(() => Boolean(connectionId.value && targetDbName.value.trim() && files.value.length))

watch(() => props.connections, (items) => {
  if (!items.some((item) => item.id === connectionId.value)) {
    connectionId.value = items[0]?.id || ''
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

async function loadDatabases(): Promise<void> {
  if (!connectionId.value) {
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

function handleFileChange(file: UploadFile): void {
  const raw = file.raw
  if (!raw) {
    return
  }
  if (!raw.name.toLowerCase().endsWith('.sql')) {
    ElMessage.error('仅支持 .sql 文件')
    fileList.value = fileList.value.filter((item) => item.uid !== file.uid)
    return
  }
  syncFiles()
}

function syncFiles(): void {
  const selected: File[] = []
  fileList.value.forEach((item) => {
    if (item.raw) {
      selected.push(item.raw)
    }
  })
  files.value = selected
  analysis.value = null
  importError.value = ''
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
</script>
