<template>
  <div class="db-page">
    <header class="db-hero">
      <div>
        <span class="tool-eyebrow">DATABASE TOOLBOX</span>
        <div class="title-row">
          <h1 class="tool-title">数据库迁移比对</h1>
          <el-tooltip content="功能说明">
            <button type="button" class="info-trigger" aria-label="查看数据库迁移比对功能说明" @click="infoOpen = true">
              <el-icon><WarningFilled /></el-icon>
            </button>
          </el-tooltip>
        </div>
      </div>
      <ConnectionManager
        v-model="managerConnectionId"
        :connections="connections"
        :selector="false"
        @refresh="loadConnections"
      />
    </header>

    <el-empty v-if="!loadingConnections && connections.length < 2" description="比对与迁移至少需要两个可用连接">
      <ConnectionManager
        :connections="connections"
        :selector="false"
        button-text="管理或新增连接"
        @refresh="loadConnections"
      />
    </el-empty>

    <template v-else>
      <section class="db-card compare-card">
        <header class="db-card-header">
          <div>
            <h2>源库 / 目标库与表清单</h2>
          </div>
          <el-tag type="info" effect="plain">同引擎迁移</el-tag>
        </header>
        <div class="db-card-body">
          <ComparePanel
            v-model:source-connection-id="sourceConnectionId"
            v-model:source-db="sourceDb"
            v-model:target-connection-id="targetConnectionId"
            v-model:target-db="targetDb"
            v-model:selected-tables="selectedTables"
            :connections="connections"
            :source-databases="sourceDatabases"
            :target-databases="targetDatabases"
            :source-tables="sourceTables"
            :target-tables="targetTables"
            :source-table-comments="sourceTableComments"
            :target-table-comments="targetTableComments"
            :source-rows="sourceRows"
            :target-rows="targetRows"
            :source-status="sourceStatus"
            :target-status="targetStatus"
            :source-bytes="sourceBytes"
            :target-bytes="targetBytes"
            :results="results"
            :busy-type="busyType"
            :cross-engine="crossEngine"
            @connection-change="handleConnectionChange"
            @refresh-databases="refreshDatabases"
            @db-change="refreshTablesForSide"
            @refresh-tables="refreshTablesForSide"
            @load-sizes="loadSizes"
            @compare="runCompare"
            @table-action="handleTableAction"
          />

          <MigrationExecutePanel
            ref="migrationPanelRef"
            :source-connection-id="sourceConnectionId"
            :source-db="sourceDb"
            :target-connection-id="targetConnectionId"
            :target-db="targetDb"
            :selected-tables="selectedTables"
            :cross-engine="crossEngine"
            :same-target="sameTarget"
            @completed="handleMigrationCompleted"
          />
        </div>
      </section>

      <section class="db-card db-tabs-card">
        <el-tabs v-model="activeTab">
          <el-tab-pane label="比对结果摘要" name="results">
            <CompareResultTable :results="results" />
          </el-tab-pane>
          <el-tab-pane label="历史比对任务" name="tasks">
            <el-table :data="tasks" empty-text="暂无历史比对任务">
              <el-table-column prop="createTime" label="时间" min-width="170" />
              <el-table-column prop="sourceDb" label="源库" min-width="130" />
              <el-table-column prop="targetDb" label="目标库" min-width="130" />
              <el-table-column label="类型" width="120">
                <template #default="scope">{{ compareTypeLabel(scope.row.compareType) }}</template>
              </el-table-column>
              <el-table-column label="状态" width="100">
                <template #default="scope">
                  <el-tag :type="scope.row.status === 'SUCCESS' ? 'success' : 'danger'" size="small">
                    {{ scope.row.status === 'SUCCESS' ? '成功' : '失败' }}
                  </el-tag>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>
          <el-tab-pane label="迁移日志" name="logs">
            <el-table :data="migrationLogs" empty-text="暂无迁移日志">
              <el-table-column prop="createTime" label="时间" min-width="170" />
              <el-table-column prop="connectionAlias" label="目标连接" min-width="130" />
              <el-table-column prop="dbName" label="数据库" min-width="120" />
              <el-table-column prop="action" label="动作" width="120" />
              <el-table-column prop="mode" label="模式" width="150" />
              <el-table-column prop="tableSummary" label="表" min-width="220" show-overflow-tooltip />
              <el-table-column label="状态" width="100">
                <template #default="scope">
                  <el-tag :type="scope.row.status === 'SUCCESS' ? 'success' : 'danger'" size="small">
                    {{ scope.row.status === 'SUCCESS' ? '成功' : '失败' }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="errorMessage" label="说明" min-width="220" show-overflow-tooltip />
            </el-table>
          </el-tab-pane>
          <el-tab-pane label="失败残留对象" name="cleanup">
            <CleanupArtifactPanel :connections="connections" @cleaned="refreshLogs" />
          </el-tab-pane>
        </el-tabs>
      </section>
    </template>

    <FeatureInfoDialog v-model="infoOpen" kind="migration" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { WarningFilled } from '@element-plus/icons-vue'
import type {
  CompareRequest,
  CompareResponse,
  CompareTask,
  CompareType,
  DbConnection,
  DbTableInfo,
  MigrationLog,
  MigrationMode,
  MigrationResult,
} from '@/types/db'
import { listConnections, listDatabases, listTableInfos, testConnection } from '@/api/dbConnection'
import { getBackupSize } from '@/api/dbBackup'
import { compareTables, getCompareTasks, getMigrationLogs } from '@/api/dbMigration'
import ConnectionManager from '@/components/db/ConnectionManager.vue'
import FeatureInfoDialog from '@/components/db/FeatureInfoDialog.vue'
import CleanupArtifactPanel from '@/components/db/CleanupArtifactPanel.vue'
import ComparePanel from '@/components/migration/ComparePanel.vue'
import CompareResultTable from '@/components/migration/CompareResultTable.vue'
import MigrationExecutePanel from '@/components/migration/MigrationExecutePanel.vue'

type Side = 'source' | 'target'

const route = useRoute()
const connections = ref<DbConnection[]>([])
const loadingConnections = ref(true)
const managerConnectionId = ref('')
const infoOpen = ref(false)
const activeTab = ref(route.query.tab === 'cleanup' ? 'cleanup' : 'results')

const sourceConnectionId = ref('')
const sourceDb = ref('')
const sourceDatabases = ref<string[]>([])
const sourceTables = ref<string[]>([])
const sourceTableComments = ref<Record<string, string>>({})
const sourceRows = ref<Record<string, number | undefined>>({})
const sourceBytes = ref<Record<string, number | undefined>>({})
const sourceStatus = ref<'checking' | 'ok' | 'error' | 'unknown'>('unknown')

const targetConnectionId = ref('')
const targetDb = ref('')
const targetDatabases = ref<string[]>([])
const targetTables = ref<string[]>([])
const targetTableComments = ref<Record<string, string>>({})
const targetRows = ref<Record<string, number | undefined>>({})
const targetBytes = ref<Record<string, number | undefined>>({})
const targetStatus = ref<'checking' | 'ok' | 'error' | 'unknown'>('unknown')

const selectedTables = ref<string[]>([])
const results = ref<Partial<Record<CompareType, CompareResponse>>>({})
const busyType = ref<CompareType | ''>('')
const tasks = ref<CompareTask[]>([])
const migrationLogs = ref<MigrationLog[]>([])
const migrationPanelRef = ref<{ startTableAction: (table: string, mode: MigrationMode) => Promise<void> } | null>(null)

const sourceConnection = computed(() => connections.value.find((item) => item.id === sourceConnectionId.value))
const targetConnection = computed(() => connections.value.find((item) => item.id === targetConnectionId.value))
const crossEngine = computed(() => Boolean(sourceConnection.value && targetConnection.value
  && family(sourceConnection.value.dialect) !== family(targetConnection.value.dialect)))
const sameTarget = computed(() => Boolean(sourceConnectionId.value && sourceConnectionId.value === targetConnectionId.value
  && sourceDb.value && sourceDb.value === targetDb.value))

async function loadConnections(): Promise<void> {
  loadingConnections.value = true
  try {
    connections.value = await listConnections()
    if (!connections.value.some((item) => item.id === managerConnectionId.value)) {
      managerConnectionId.value = ''
    }
    if (!connections.value.some((item) => item.id === sourceConnectionId.value)) {
      sourceConnectionId.value = connections.value[0]?.id || ''
    }
    if (!connections.value.some((item) => item.id === targetConnectionId.value)) {
      targetConnectionId.value = connections.value[1]?.id || ''
    }
    await Promise.all([handleConnectionChange('source', true), handleConnectionChange('target', true)])
    await refreshTablesForBothSides()
  } finally {
    loadingConnections.value = false
  }
}

async function handleConnectionChange(side: Side, deferTableRefresh = false): Promise<void> {
  const connection = side === 'source' ? sourceConnection.value : targetConnection.value
  if (side === 'source') {
    sourceDatabases.value = []
    sourceTables.value = []
    sourceTableComments.value = {}
    sourceRows.value = {}
    sourceBytes.value = {}
    sourceStatus.value = 'unknown'
    sourceDb.value = connection?.dbName || ''
  } else {
    targetDatabases.value = []
    targetTables.value = []
    targetTableComments.value = {}
    targetRows.value = {}
    targetBytes.value = {}
    targetStatus.value = 'unknown'
    targetDb.value = connection?.dbName || ''
  }
  await checkConnection(side)
  if (side === 'source' ? sourceStatus.value === 'ok' : targetStatus.value === 'ok') {
    await refreshDatabases(side, !deferTableRefresh)
  }
}

async function checkConnection(side: Side): Promise<void> {
  const connectionId = side === 'source' ? sourceConnectionId.value : targetConnectionId.value
  if (!connectionId) return
  if (side === 'source') {
    sourceStatus.value = 'checking'
  } else {
    targetStatus.value = 'checking'
  }
  try {
    const result = await testConnection(connectionId)
    if (side === 'source') {
      sourceStatus.value = result.success ? 'ok' : 'error'
    } else {
      targetStatus.value = result.success ? 'ok' : 'error'
    }
  } catch {
    if (side === 'source') {
      sourceStatus.value = 'error'
    } else {
      targetStatus.value = 'error'
    }
  }
}

async function refreshDatabases(side: Side, refreshTables = true): Promise<void> {
  const connectionId = side === 'source' ? sourceConnectionId.value : targetConnectionId.value
  if (!connectionId) return
  let databases: string[] = []
  try {
    databases = await listDatabases(connectionId)
  } catch {
    databases = []
  }
  if (side === 'source') {
    sourceDatabases.value = databases
    if (!databases.includes(sourceDb.value)) {
      sourceDb.value = databases.includes(sourceConnection.value?.dbName || '')
        ? sourceConnection.value?.dbName || '' : databases[0] || ''
    }
  } else {
    targetDatabases.value = databases
    if (!databases.includes(targetDb.value)) {
      targetDb.value = databases.includes(targetConnection.value?.dbName || '')
        ? targetConnection.value?.dbName || '' : databases[0] || ''
    }
  }
  if (refreshTables) await refreshTablesForSide(side)
}

async function fetchTableInfos(side: Side): Promise<DbTableInfo[]> {
  const connectionId = side === 'source' ? sourceConnectionId.value : targetConnectionId.value
  const dbName = side === 'source' ? sourceDb.value : targetDb.value
  if (!connectionId || !dbName) return []
  try {
    return await listTableInfos(connectionId, dbName)
  } catch {
    return []
  }
}

function applyTableInfos(side: Side, infos: DbTableInfo[]): void {
  if (side === 'source') {
    sourceTables.value = infos.map((item) => item.name)
    sourceTableComments.value = Object.fromEntries(infos.map((item) => [item.name, item.comment]))
  } else {
    targetTables.value = infos.map((item) => item.name)
    targetTableComments.value = Object.fromEntries(infos.map((item) => [item.name, item.comment]))
  }
}

function selectSourceTables(): void {
  selectedTables.value = Array.from(new Set(sourceTables.value)).sort((a, b) => a.localeCompare(b))
}

async function refreshTablesForSide(side: Side): Promise<void> {
  applyTableInfos(side, await fetchTableInfos(side))
  selectSourceTables()
}

async function refreshTablesForBothSides(): Promise<void> {
  const [sourceInfos, targetInfos] = await Promise.all([fetchTableInfos('source'), fetchTableInfos('target')])
  applyTableInfos('source', sourceInfos)
  applyTableInfos('target', targetInfos)
  selectSourceTables()
}

async function loadSizes(side: Side): Promise<void> {
  const connectionId = side === 'source' ? sourceConnectionId.value : targetConnectionId.value
  const dbName = side === 'source' ? sourceDb.value : targetDb.value
  const tables = side === 'source' ? sourceTables.value : targetTables.value
  if (!connectionId || !dbName) return
  const response = await getBackupSize({ connectionId, dbName, tables, mode: 'ESTIMATE' })
  const map: Record<string, number | undefined> = {}
  const bytes: Record<string, number | undefined> = {}
  response.items.forEach((item) => {
    map[item.table] = item.rows
    bytes[item.table] = item.bytes
  })
  if (side === 'source') {
    sourceRows.value = map
    sourceBytes.value = bytes
  } else {
    targetRows.value = map
    targetBytes.value = bytes
  }
}

async function runCompare(type: CompareType): Promise<void> {
  busyType.value = type
  try {
    const response = await compareTables(type, buildCompareRequest())
    results.value = { ...results.value, [type]: response }
    activeTab.value = 'results'
    await loadTasks()
  } finally {
    busyType.value = ''
  }
}

async function handleTableAction(table: string, mode: MigrationMode): Promise<void> {
  await migrationPanelRef.value?.startTableAction(table, mode)
}

function buildCompareRequest(): CompareRequest {
  return {
    sourceConnectionId: sourceConnectionId.value,
    sourceDb: sourceDb.value,
    targetConnectionId: targetConnectionId.value,
    targetDb: targetDb.value,
    tables: selectedTables.value,
  }
}

async function loadTasks(): Promise<void> {
  tasks.value = await getCompareTasks(1, 20)
}

async function refreshLogs(): Promise<void> {
  migrationLogs.value = await getMigrationLogs(1, 20)
}

async function handleMigrationCompleted(_result: MigrationResult): Promise<void> {
  await Promise.all([loadTasks(), refreshLogs()])
  activeTab.value = 'logs'
}

function family(dialect: DbConnection['dialect']): string {
  return dialect === 'MYSQL' || dialect === 'TDSQL' ? 'MYSQL' : 'POSTGRESQL'
}

function compareTypeLabel(type: CompareType): string {
  return ({ STRUCTURE: '表结构', ROW_COUNT: '行数', FULL_DATA: '完整数据' })[type]
}

onMounted(async () => {
  await Promise.all([loadConnections(), loadTasks(), refreshLogs()])
})
</script>

<style scoped>
.compare-card {
  margin-bottom: 16px;
}
</style>
