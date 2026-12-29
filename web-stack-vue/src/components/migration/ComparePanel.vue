<template>
  <section class="compare-panel">
    <div class="connection-grid">
      <div class="endpoint-card">
        <div class="endpoint-title"><span>源数据库</span><el-tag size="small" effect="plain">读取来源</el-tag></div>
        <div class="endpoint-fields">
          <el-select
            v-model="sourceConnectionId"
            placeholder="选择源连接"
            filterable
            @change="emit('connection-change', 'source')"
          >
            <el-option v-for="item in connections" :key="item.id" :label="item.alias" :value="item.id" />
          </el-select>
          <div class="inline-control">
            <el-select v-model="sourceDb" filterable placeholder="选择源数据库" @change="emit('db-change', 'source')">
              <el-option v-for="name in sourceDatabases" :key="name" :label="name" :value="name" />
            </el-select>
            <el-tooltip content="刷新数据库列表">
              <el-button :icon="Refresh" circle aria-label="刷新源数据库列表" @click="emit('refresh-databases', 'source')" />
            </el-tooltip>
          </div>
        </div>
        <div class="endpoint-actions">
          <el-button size="small" :disabled="!sourceConnectionId || !sourceDb" @click="emit('refresh-tables', 'source')">加载表清单</el-button>
          <el-button size="small" :disabled="!sourceConnectionId || !sourceDb" @click="emit('load-sizes', 'source')">加载数据量</el-button>
          <span>{{ sourceTables.length }} 张表</span>
        </div>
      </div>

      <div class="endpoint-divider"><el-icon><Right /></el-icon></div>

      <div class="endpoint-card">
        <div class="endpoint-title"><span>目标数据库</span><el-tag size="small" effect="plain">写入目标</el-tag></div>
        <div class="endpoint-fields">
          <el-select
            v-model="targetConnectionId"
            placeholder="选择目标连接"
            filterable
            @change="emit('connection-change', 'target')"
          >
            <el-option v-for="item in connections" :key="item.id" :label="item.alias" :value="item.id" />
          </el-select>
          <div class="inline-control">
            <el-select v-model="targetDb" filterable placeholder="选择目标数据库" @change="emit('db-change', 'target')">
              <el-option v-for="name in targetDatabases" :key="name" :label="name" :value="name" />
            </el-select>
            <el-tooltip content="刷新数据库列表">
              <el-button :icon="Refresh" circle aria-label="刷新目标数据库列表" @click="emit('refresh-databases', 'target')" />
            </el-tooltip>
          </div>
        </div>
        <div class="endpoint-actions">
          <el-button size="small" :disabled="!targetConnectionId || !targetDb" @click="emit('refresh-tables', 'target')">加载表清单</el-button>
          <el-button size="small" :disabled="!targetConnectionId || !targetDb" @click="emit('load-sizes', 'target')">加载数据量</el-button>
          <span>{{ targetTables.length }} 张表</span>
        </div>
      </div>
    </div>

    <el-alert
      v-if="crossEngine"
      type="warning"
      :closable="false"
      show-icon
      title="跨引擎仅支持只读比对，迁移已禁用"
      description="MySQL/TDSQL 属于 MySQL 兼容族，PostgreSQL/GaussDB 属于 PostgreSQL 兼容族。"
    />
    <el-alert
      v-else-if="sameTarget"
      type="info"
      :closable="false"
      show-icon
      title="源库与目标库相同，请调整连接或数据库后再比对或迁移"
    />

    <div class="compare-toolbar">
      <div>
        <strong>比对与迁移范围</strong>
        <span>已选择 {{ selectedTables.length }} / {{ tableRows.length }} 张表</span>
      </div>
      <div class="compare-actions">
        <el-button :loading="busyType === 'STRUCTURE'" :disabled="!canCompare" @click="emit('compare', 'STRUCTURE')">表结构比对</el-button>
        <el-button :loading="busyType === 'ROW_COUNT'" :disabled="!canCompare" @click="emit('compare', 'ROW_COUNT')">行数比对</el-button>
        <el-button :loading="busyType === 'FULL_DATA'" :disabled="!canCompare" @click="emit('compare', 'FULL_DATA')">完整数据比对</el-button>
      </div>
    </div>

    <el-table :data="tableRows" border empty-text="请选择两侧数据库并加载表清单">
      <el-table-column width="48" align="center">
        <template #header>
          <el-checkbox
            :model-value="tableRows.length > 0 && selectedTables.length === tableRows.length"
            :indeterminate="selectedTables.length > 0 && selectedTables.length < tableRows.length"
            aria-label="全选表"
            @change="toggleAll"
          />
        </template>
        <template #default="scope">
          <el-checkbox
            :model-value="selectedTables.includes(scope.row.name)"
            :aria-label="`选择表 ${scope.row.name}`"
            @change="toggleTable(scope.row.name, Boolean($event))"
          />
        </template>
      </el-table-column>
      <el-table-column prop="name" label="表名" min-width="180" show-overflow-tooltip />
      <el-table-column label="源中文名" min-width="160" show-overflow-tooltip>
        <template #default="scope">{{ scope.row.sourceComment || '-' }}</template>
      </el-table-column>
      <el-table-column label="目标中文名" min-width="160" show-overflow-tooltip>
        <template #default="scope">{{ scope.row.targetComment || '-' }}</template>
      </el-table-column>
      <el-table-column label="存在情况" width="120">
        <template #default="scope">
          <el-tag :type="scope.row.sourceExists && scope.row.targetExists ? 'success' : 'warning'" size="small">
            {{ existenceLabel(scope.row) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="源行数" width="110" align="right">
        <template #default="scope"><span class="numeric">{{ rowText(sourceRows[scope.row.name]) }}</span></template>
      </el-table-column>
      <el-table-column label="目标行数" width="110" align="right">
        <template #default="scope"><span class="numeric">{{ rowText(targetRows[scope.row.name]) }}</span></template>
      </el-table-column>
      <el-table-column label="源大小" width="100" align="right">
        <template #default="scope"><span class="numeric">{{ sizeText(sourceBytes[scope.row.name]) }}</span></template>
      </el-table-column>
      <el-table-column label="目标大小" width="100" align="right">
        <template #default="scope"><span class="numeric">{{ sizeText(targetBytes[scope.row.name]) }}</span></template>
      </el-table-column>
      <el-table-column label="比对状态" min-width="260">
        <template #default="scope">
          <div class="status-badges">
            <button
              v-for="type in compareTypes"
              :key="type"
              type="button"
              class="status-badge"
              :class="statusClass(resultFor(scope.row.name, type)?.status)"
              :disabled="!resultFor(scope.row.name, type)"
              @click="openDetail(scope.row.name, type)"
            >{{ typeShort(type) }} {{ statusShort(resultFor(scope.row.name, type)?.status) }}</button>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="190" fixed="right">
        <template #default="scope">
          <div class="row-actions">
            <el-button
              link
              type="primary"
              size="small"
              :disabled="!canMigrateRow(scope.row, false)"
              @click="emit('table-action', scope.row.name, 'STRUCTURE')"
            >结构</el-button>
            <el-button
              link
              type="success"
              size="small"
              :disabled="!canMigrateRow(scope.row, true)"
              @click="emit('table-action', scope.row.name, 'DATA')"
            >数据</el-button>
            <el-button
              link
              type="warning"
              size="small"
              :disabled="!canMigrateRow(scope.row, false)"
              @click="emit('table-action', scope.row.name, 'STRUCTURE_AND_DATA')"
            >结构+数据</el-button>
          </div>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="detailOpen" :title="`差异详情 · ${detailTable}`" width="min(720px, 94vw)" append-to-body>
      <div class="detail-grid">
        <article v-for="type in compareTypes" :key="type" class="detail-card">
          <h3>{{ typeLabel(type) }}</h3>
          <template v-if="resultFor(detailTable, type)">
            <el-tag :type="statusTagType(resultFor(detailTable, type)?.status)" size="small">
              {{ statusLabel(resultFor(detailTable, type)?.status) }}
            </el-tag>
            <p v-if="resultFor(detailTable, type)?.structureDiff">{{ resultFor(detailTable, type)?.structureDiff }}</p>
            <p v-if="resultFor(detailTable, type)?.dataDiff">{{ resultFor(detailTable, type)?.dataDiff }}</p>
            <p v-if="resultFor(detailTable, type)?.skipReason">{{ resultFor(detailTable, type)?.skipReason }}</p>
            <p v-if="resultFor(detailTable, type)?.status === 'SAME'">未发现差异。</p>
          </template>
          <p v-else class="muted">尚未执行该类型比对。</p>
        </article>
      </div>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { Right, Refresh } from '@element-plus/icons-vue'
import type { DbConnection, CompareResponse, CompareResultItem, CompareType, MigrationMode } from '@/types/db'

type Side = 'source' | 'target'

const props = defineProps<{
  connections: DbConnection[]
  sourceDatabases: string[]
  targetDatabases: string[]
  sourceTables: string[]
  targetTables: string[]
  sourceTableComments: Record<string, string>
  targetTableComments: Record<string, string>
  sourceRows: Record<string, number | undefined>
  targetRows: Record<string, number | undefined>
  sourceBytes: Record<string, number | undefined>
  targetBytes: Record<string, number | undefined>
  results: Partial<Record<CompareType, CompareResponse>>
  busyType: CompareType | ''
  crossEngine: boolean
}>()
const emit = defineEmits<{
  'connection-change': [side: Side]
  'refresh-databases': [side: Side]
  'db-change': [side: Side]
  'refresh-tables': [side: Side]
  'load-sizes': [side: Side]
  compare: [type: CompareType]
  'table-action': [table: string, mode: MigrationMode]
}>()

const sourceConnectionId = defineModel<string>('sourceConnectionId', { required: true })
const sourceDb = defineModel<string>('sourceDb', { required: true })
const targetConnectionId = defineModel<string>('targetConnectionId', { required: true })
const targetDb = defineModel<string>('targetDb', { required: true })
const selectedTables = defineModel<string[]>('selectedTables', { required: true })
const detailOpen = ref(false)
const detailTable = ref('')
const compareTypes: CompareType[] = ['STRUCTURE', 'ROW_COUNT', 'FULL_DATA']

interface TableRow {
  name: string
  sourceComment: string
  targetComment: string
  sourceExists: boolean
  targetExists: boolean
}

const tableRows = computed<TableRow[]>(() => Array.from(new Set([...props.sourceTables, ...props.targetTables]))
  .sort((left, right) => left.localeCompare(right))
  .map((name) => ({
    name,
    sourceComment: props.sourceTableComments[name] || '',
    targetComment: props.targetTableComments[name] || '',
    sourceExists: props.sourceTables.includes(name),
    targetExists: props.targetTables.includes(name),
  })))
const sameTarget = computed(() => Boolean(sourceConnectionId.value && sourceConnectionId.value === targetConnectionId.value
  && sourceDb.value && sourceDb.value === targetDb.value))
const canCompare = computed(() => Boolean(sourceConnectionId.value && sourceDb.value && targetConnectionId.value
  && targetDb.value && selectedTables.value.length && !props.crossEngine && !sameTarget.value && !props.busyType))

function toggleTable(name: string, checked: boolean): void {
  selectedTables.value = checked
    ? Array.from(new Set([...selectedTables.value, name]))
    : selectedTables.value.filter((item) => item !== name)
}

function toggleAll(checked: string | number | boolean): void {
  selectedTables.value = checked ? tableRows.value.map((row) => row.name) : []
}

function canMigrateRow(row: TableRow, requireTarget: boolean): boolean {
  return Boolean(!props.crossEngine && !sameTarget.value && row.sourceExists
    && (!requireTarget || row.targetExists))
}

function existenceLabel(row: TableRow): string {
  if (row.sourceExists && row.targetExists) return '双方存在'
  return row.sourceExists ? '源库独有' : '目标独有'
}

function rowText(value?: number): string {
  return value === undefined || value === null ? '-' : value.toLocaleString()
}

function sizeText(value?: number): string {
  if (value === undefined || value === null) return '-'
  return value < 1024 * 1024 ? `${(value / 1024).toFixed(1)} KB` : `${(value / 1024 / 1024).toFixed(1)} MB`
}

function resultFor(table: string, type: CompareType): CompareResultItem | undefined {
  return props.results[type]?.items.find((item) => item.table === table)
}

function openDetail(table: string, type: CompareType): void {
  detailTable.value = table
  detailOpen.value = true
  void type
}

function typeShort(type: CompareType): string {
  return ({ STRUCTURE: '结构', ROW_COUNT: '行数', FULL_DATA: '数据' })[type]
}

function typeLabel(type: CompareType): string {
  return ({ STRUCTURE: '表结构比对', ROW_COUNT: '行数比对', FULL_DATA: '完整数据比对' })[type]
}

function statusShort(status?: string): string {
  if (!status) return '未比对'
  return ({ SAME: '一致', DIFFERENT: '差异', UNSUPPORTED: '不支持', ERROR: '失败' } as Record<string, string>)[status] || status
}

function statusLabel(status?: string): string {
  return statusShort(status)
}

function statusClass(status?: string): string {
  return status ? `is-${status.toLowerCase()}` : 'is-empty'
}

function statusTagType(status?: string): 'success' | 'warning' | 'danger' | 'info' {
  if (status === 'SAME') return 'success'
  if (status === 'DIFFERENT') return 'warning'
  if (status === 'ERROR') return 'danger'
  return 'info'
}
</script>

<style scoped>
.compare-panel {
  display: grid;
  gap: 16px;
}

.connection-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 34px minmax(0, 1fr);
  gap: 10px;
  align-items: center;
}

.endpoint-card {
  display: grid;
  gap: 12px;
  padding: 16px;
  background: var(--color-background);
  border: 1px solid var(--color-border);
  border-radius: 12px;
}

.endpoint-title,
.endpoint-actions,
.compare-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.endpoint-title span,
.compare-toolbar strong {
  color: var(--color-primary);
  font-weight: 700;
}

.endpoint-fields {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.inline-control {
  display: flex;
  gap: 6px;
}

.inline-control .el-select {
  flex: 1;
  min-width: 0;
}

.endpoint-actions {
  color: var(--color-muted-foreground);
  font-size: 12px;
}

.endpoint-divider {
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--color-accent);
  font-size: 24px;
}

.compare-toolbar span {
  margin-left: 10px;
  color: var(--color-muted-foreground);
  font-size: 12px;
}

.compare-actions,
.status-badges,
.row-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.row-actions {
  gap: 2px;
}

.status-badge {
  padding: 3px 8px;
  color: var(--color-muted-foreground);
  font-size: 12px;
  cursor: pointer;
  background: var(--color-muted);
  border: 1px solid transparent;
  border-radius: 999px;
}

.status-badge:disabled {
  cursor: default;
  opacity: 0.65;
}

.status-badge.is-same { color: var(--color-success); background: #dcfce7; }
.status-badge.is-different { color: #b45309; background: #fef3c7; }
.status-badge.is-error { color: var(--color-destructive); background: #fee2e2; }
.status-badge.is-unsupported { color: #475569; background: #e2e8f0; }

.numeric {
  font-variant-numeric: tabular-nums;
}

.detail-grid {
  display: grid;
  gap: 12px;
}

.detail-card {
  padding: 14px;
  background: var(--color-background);
  border: 1px solid var(--color-border);
  border-radius: 10px;
}

.detail-card h3 {
  margin: 0 0 10px;
  color: var(--color-primary);
  font-size: 14px;
}

.detail-card p {
  margin: 10px 0 0;
  color: var(--color-secondary);
  line-height: 1.65;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.detail-card .muted { color: var(--color-muted-foreground); }

@media (max-width: 980px) {
  .connection-grid {
    grid-template-columns: 1fr;
  }

  .endpoint-divider {
    transform: rotate(90deg);
  }
}

@media (max-width: 680px) {
  .endpoint-fields,
  .compare-toolbar {
    grid-template-columns: 1fr;
    align-items: stretch;
    flex-direction: column;
  }

  .compare-actions {
    display: grid;
  }
}
</style>
