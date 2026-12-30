<template>
  <section class="db-card">
    <header class="db-card-header">
      <div>
        <h2><el-icon><Download /></el-icon> 导出数据库</h2>
      </div>
      <el-tag type="info" effect="plain">导出</el-tag>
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
          <label>数据库</label>
          <div class="inline-control">
            <el-select v-model="selectedDb" class="full-width" filterable placeholder="选择数据库" @change="handleDatabaseChange">
              <el-option v-for="name in databases" :key="name" :label="name" :value="name" />
            </el-select>
            <el-tooltip content="刷新库列表">
              <el-button :icon="Refresh" :loading="loadingDatabases" circle aria-label="刷新库列表" @click="loadDatabases" />
            </el-tooltip>
          </div>
        </div>
      </div>

      <div class="option-group">
        <label class="group-title">导出范围</label>
        <el-radio-group v-model="wholeDb">
          <el-radio-button :value="true">整库</el-radio-button>
          <el-radio-button :value="false">部分表</el-radio-button>
        </el-radio-group>
      </div>

      <div v-if="!wholeDb" class="field-block">
        <div class="field-heading">
          <label>选择数据表</label>
          <el-button link type="primary" :loading="loadingTables" @click="loadTables">刷新表清单</el-button>
        </div>
        <el-select v-model="selectedTables" multiple filterable collapse-tags collapse-tags-tooltip class="full-width" placeholder="请选择至少一张表">
          <el-option v-for="table in tables" :key="table" :label="table" :value="table" />
        </el-select>
      </div>

      <div class="option-group">
        <label class="group-title">导出内容</label>
        <el-checkbox-group v-model="contentParts">
          <el-checkbox value="structure">表结构</el-checkbox>
          <el-checkbox value="data">表数据</el-checkbox>
          <el-checkbox value="indexes">索引</el-checkbox>
        </el-checkbox-group>
      </div>

      <div class="option-group">
        <label class="group-title">统计数据量</label>
        <div class="size-stat-row">
          <div class="size-stat-actions">
            <el-button
              :disabled="!canOperate || !ready || Boolean(sizing)"
              :loading="sizing === 'ESTIMATE'"
              @click="calculateSize('ESTIMATE')"
            >快速估算</el-button>
            <el-button
              :disabled="!canOperate || !ready || Boolean(sizing)"
              :loading="sizing === 'EXACT'"
              @click="calculateSize('EXACT')"
            >精确统计</el-button>
          </div>
          <span v-if="sizeSummaryVisible" class="size-summary" role="status" aria-atomic="true">
            {{ sizeSummary }}
          </span>
        </div>
      </div>

      <div v-if="sizeItems.length" class="size-list">
        <div v-for="item in sizeItems" :key="item.table" class="size-row">
          <span>{{ item.table }}</span>
          <strong>{{ item.rows?.toLocaleString() ?? '-' }} 行 · {{ formatBytes(item.bytes) }}</strong>
        </div>
      </div>

      <el-divider />

      <div class="field-block">
        <div class="field-heading">
          <label>附加对象</label>
          <el-button link :disabled="!canOperate || !ready || !extraTypes.length" :loading="exportingExtra" @click="exportExtras">导出附加对象</el-button>
        </div>
        <el-checkbox-group v-model="extraTypes">
          <el-checkbox value="VIEW">视图</el-checkbox>
          <el-checkbox value="PROCEDURE">存储过程</el-checkbox>
          <el-checkbox value="TRIGGER">触发器</el-checkbox>
          <el-checkbox value="FUNCTION">函数</el-checkbox>
        </el-checkbox-group>
      </div>

      <div class="card-footer">
        <span class="selection-summary">{{ scopeSummary }}</span>
        <el-button type="primary" :icon="Download" :disabled="!canOperate || !ready" :loading="exporting" @click="exportDatabase">
          导出 SQL
        </el-button>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Download, Refresh } from '@element-plus/icons-vue'
import type { DbConnection, TableSize } from '@/types/db'
import { listDatabases, listTables, testConnection } from '@/api/dbConnection'
import ConnectionStatusDot from '@/components/db/ConnectionStatusDot.vue'
import { exportBackup, exportExtraObjects, getBackupSize } from '@/api/dbBackup'

const props = defineProps<{ connections: DbConnection[] }>()
const emit = defineEmits<{ completed: [] }>()
const connectionId = ref('')
const selectedDb = ref('')
const databases = ref<string[]>([])
const tables = ref<string[]>([])
const selectedTables = ref<string[]>([])
const wholeDb = ref(true)
const contentParts = ref<string[]>(['structure', 'data', 'indexes'])
const extraTypes = ref<string[]>([])
const sizeItems = ref<TableSize[]>([])
const sizeSummaryVisible = ref(false)
const loadingDatabases = ref(false)
const loadingTables = ref(false)
const sizing = ref<'' | 'ESTIMATE' | 'EXACT'>('')
const exporting = ref(false)
const exportingExtra = ref(false)
const statusState = ref<'checking' | 'ok' | 'error' | 'unknown'>('unknown')

const canOperate = computed(() => Boolean(connectionId.value && selectedDb.value && contentParts.value.length
  && (wholeDb.value || selectedTables.value.length)))
const scopeSummary = computed(() => {
  if (!canOperate.value) {
    return '请选择连接与数据库'
  }
  return wholeDb.value ? '整库导出为单个 SQL 文件' : `已选择 ${selectedTables.value.length} 张表`
})
const ready = computed(() => statusState.value === 'ok')
const sizeSummary = computed(() => {
  const rows = sizeItems.value.reduce<number>((sum, item) => sum + (item.rows ?? 0), 0)
  const bytes = sizeItems.value.reduce<number>((sum, item) => sum + (item.bytes ?? 0), 0)
  return `汇总：${rows.toLocaleString()} 行 · ${formatBytes(bytes)}`
})

watch(() => props.connections, (items) => {
  if (connectionId.value && !items.some((item) => item.id === connectionId.value)) {
    connectionId.value = ''
    void handleConnectionChange()
  }
}, { immediate: true })

watch([wholeDb, selectedTables], () => {
  sizeItems.value = []
  sizeSummaryVisible.value = false
}, { deep: true })

async function handleConnectionChange(): Promise<void> {
  selectedDb.value = props.connections.find((item) => item.id === connectionId.value)?.dbName || ''
  selectedTables.value = []
  sizeItems.value = []
  sizeSummaryVisible.value = false
  await loadDatabases()
}

async function handleDatabaseChange(): Promise<void> {
  sizeItems.value = []
  sizeSummaryVisible.value = false
  await loadTables()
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
    if (!databases.value.includes(selectedDb.value)) {
      selectedDb.value = databases.value[0] || ''
    }
    await loadTables()
  } finally {
    loadingDatabases.value = false
  }
}

async function loadTables(): Promise<void> {
  if (!connectionId.value || !selectedDb.value) {
    tables.value = []
    return
  }
  loadingTables.value = true
  try {
    tables.value = await listTables(connectionId.value, selectedDb.value)
    selectedTables.value = selectedTables.value.filter((name) => tables.value.includes(name))
  } finally {
    loadingTables.value = false
  }
}

async function calculateSize(mode: 'ESTIMATE' | 'EXACT'): Promise<void> {
  sizing.value = mode
  sizeSummaryVisible.value = false
  try {
    const response = await getBackupSize({
      connectionId: connectionId.value,
      dbName: selectedDb.value,
      tables: wholeDb.value ? [] : selectedTables.value,
      mode,
    })
    sizeItems.value = response.items
    sizeSummaryVisible.value = true
    ElMessage.success(response.mode === 'EXACT' ? '精确统计完成' : '估算完成')
  } finally {
    sizing.value = ''
  }
}

async function exportDatabase(): Promise<void> {
  exporting.value = true
  try {
    await exportBackup({
      connectionId: connectionId.value,
      dbName: selectedDb.value,
      wholeDb: wholeDb.value,
      tables: wholeDb.value ? [] : selectedTables.value,
      includeStructure: contentParts.value.includes('structure'),
      includeData: contentParts.value.includes('data'),
      includeIndexes: contentParts.value.includes('indexes'),
    })
    ElMessage.success('导出文件已生成')
    emit('completed')
  } catch (error) {
    if (error instanceof Error) {
      ElMessage.error(error.message)
    }
  } finally {
    exporting.value = false
  }
}

async function exportExtras(): Promise<void> {
  if (!extraTypes.value.length) {
    ElMessage.warning('请选择至少一种附加对象')
    return
  }
  exportingExtra.value = true
  try {
    await exportExtraObjects({
      connectionId: connectionId.value,
      dbName: selectedDb.value,
      objectTypes: extraTypes.value,
    })
    ElMessage.success('附加对象脚本已生成')
    emit('completed')
  } catch (error) {
    if (error instanceof Error) {
      ElMessage.error(error.message)
    }
  } finally {
    exportingExtra.value = false
  }
}

function formatBytes(value?: number): string {
  if (value === undefined || value === null) return '-'
  if (value < 1024) return `${value} B`
  if (value < 1024 * 1024) return `${(value / 1024).toFixed(1)} KB`
  return `${(value / 1024 / 1024).toFixed(1)} MB`
}

onMounted(() => {
  if (connectionId.value) {
    void handleConnectionChange()
  }
})
</script>
