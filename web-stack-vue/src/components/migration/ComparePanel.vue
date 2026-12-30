<template>
  <section class="compare-panel">
    <div class="connection-grid">
      <div class="endpoint-card">
        <div class="endpoint-title"><span>源数据库</span><el-tag size="small" effect="plain">读取来源</el-tag></div>
        <div class="endpoint-fields">
          <div class="inline-control connection-control">
            <el-select v-model="sourceConnectionId" placeholder="选择源连接" filterable @change="emit('connection-change', 'source')">
              <el-option v-for="item in connections" :key="item.id" :label="item.alias" :value="item.id" />
            </el-select>
            <el-tooltip :content="sourceStatus === 'ok' ? '连接正常' : sourceStatus === 'error' ? '连接失败' : sourceStatus === 'checking' ? '检测中' : '未检测'" placement="top">
              <ConnectionStatusDot :state="sourceStatus" />
            </el-tooltip>
          </div>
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
          <div class="endpoint-action-primary">
            <el-button size="small" :disabled="!sourceConnectionId || !sourceDb || props.sourceStatus !== 'ok'" @click="emit('refresh-tables', 'source')">加载表清单</el-button>
            <span>{{ sourceTables.length }} 张表</span>
          </div>
          <div class="endpoint-size-action">
            <el-button size="small" :disabled="!sourceConnectionId || !sourceDb || props.sourceStatus !== 'ok'" @click="emit('load-sizes', 'source')">加载数据量</el-button>
            <span v-if="sourceSizeLoaded" role="status" aria-atomic="true">总大小 {{ sourceTotalSize }}</span>
          </div>
        </div>
      </div>

      <div class="endpoint-divider"><el-icon><Right /></el-icon></div>

      <div class="endpoint-card">
        <div class="endpoint-title"><span>目标数据库</span><el-tag size="small" effect="plain">写入目标</el-tag></div>
        <div class="endpoint-fields">
          <div class="inline-control connection-control">
            <el-select v-model="targetConnectionId" placeholder="选择目标连接" filterable @change="emit('connection-change', 'target')">
              <el-option v-for="item in connections" :key="item.id" :label="item.alias" :value="item.id" />
            </el-select>
            <el-tooltip :content="targetStatus === 'ok' ? '连接正常' : targetStatus === 'error' ? '连接失败' : targetStatus === 'checking' ? '检测中' : '未检测'" placement="top">
              <ConnectionStatusDot :state="targetStatus" />
            </el-tooltip>
          </div>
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
          <div class="endpoint-action-primary">
            <el-button size="small" :disabled="!targetConnectionId || !targetDb || props.targetStatus !== 'ok'" @click="emit('refresh-tables', 'target')">加载表清单</el-button>
            <span>{{ targetTables.length }} 张表</span>
          </div>
          <div class="endpoint-size-action">
            <el-button size="small" :disabled="!targetConnectionId || !targetDb || props.targetStatus !== 'ok'" @click="emit('load-sizes', 'target')">加载数据量</el-button>
            <span v-if="targetSizeLoaded" role="status" aria-atomic="true">总大小 {{ targetTotalSize }}</span>
          </div>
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
        <span>已选择 {{ selectedSelectableCount }} / {{ selectableTableNames.length }} 张可选表</span>
      </div>
      <div class="compare-actions">
        <el-button
          v-for="type in compareTypes"
          :key="type"
          :icon="compareIcon(type)"
          :loading="busyType === type"
          :disabled="!canCompare"
          @click="emit('compare', type)"
        >{{ typeLabel(type) }}</el-button>
      </div>
    </div>

    <el-table :data="tableRows" border empty-text="请选择两侧数据库并加载表清单">
      <el-table-column width="48" align="center">
        <template #header>
          <el-checkbox
            :model-value="selectableTableNames.length > 0 && selectedSelectableCount === selectableTableNames.length"
            :indeterminate="selectedSelectableCount > 0 && selectedSelectableCount < selectableTableNames.length"
            :disabled="selectableTableNames.length === 0"
            aria-label="全选表"
            @change="toggleAll"
          />
        </template>
        <template #default="scope">
          <el-checkbox
            :model-value="scope.row.sourceExists && selectedTables.includes(scope.row.name)"
            :disabled="!scope.row.sourceExists"
            :aria-label="scope.row.sourceExists ? `选择表 ${scope.row.name}` : `表 ${scope.row.name} 仅目标库存在，不能选择`"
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
      <el-table-column label="存在情况" width="96">
        <template #default="scope">
          <el-tooltip :content="existenceLabel(scope.row)" placement="top">
            <span
              class="existence-status"
              :class="existenceClass(scope.row)"
              role="img"
              :aria-label="existenceLabel(scope.row)"
            >
              <span class="existence-box" :class="{ 'is-present': scope.row.sourceExists }"></span>
              <span class="existence-box" :class="{ 'is-present': scope.row.targetExists }"></span>
            </span>
          </el-tooltip>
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
      <el-table-column label="比对状态" width="124">
        <template #default="scope">
          <div class="status-badges">
            <el-tooltip
              v-for="type in compareTypes"
              :key="type"
              :content="statusTooltip(type, resultFor(scope.row.name, type)?.status)"
              placement="top"
            >
              <span class="icon-action-wrap">
                <button
                  type="button"
                  class="status-badge"
                  :class="statusClass(resultFor(scope.row.name, type)?.status)"
                  :disabled="!resultFor(scope.row.name, type)"
                  :aria-label="statusTooltip(type, resultFor(scope.row.name, type)?.status)"
                  @click="openDetail(scope.row.name, type)"
                >
                  <el-icon class="status-type-icon"><component :is="compareIcon(type)" /></el-icon>
                  <el-icon
                    v-if="statusIcon(resultFor(scope.row.name, type)?.status)"
                    class="status-indicator"
                  >
                    <component :is="statusIcon(resultFor(scope.row.name, type)?.status)" />
                  </el-icon>
                </button>
              </span>
            </el-tooltip>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="140" fixed="right">
        <template #default="scope">
          <div class="row-actions">
            <el-tooltip content="结构迁移" placement="top">
              <span class="icon-action-wrap">
                <el-button
                  circle
                  type="primary"
                  size="small"
                  class="row-action-button"
                  :icon="compareIcon('STRUCTURE')"
                  :disabled="!canMigrateRow(scope.row, false)"
                  aria-label="结构迁移"
                  @click="emit('table-action', scope.row.name, 'STRUCTURE')"
                />
              </span>
            </el-tooltip>
            <el-tooltip content="数据迁移" placement="top">
              <span class="icon-action-wrap">
                <el-button
                  circle
                  type="success"
                  size="small"
                  class="row-action-button"
                  :icon="compareIcon('FULL_DATA')"
                  :disabled="!canMigrateRow(scope.row, true)"
                  aria-label="数据迁移"
                  @click="emit('table-action', scope.row.name, 'DATA')"
                />
              </span>
            </el-tooltip>
            <el-tooltip content="结构+数据迁移" placement="top">
              <span class="icon-action-wrap">
                <el-button
                  type="warning"
                  size="small"
                  class="row-action-button row-action-combo"
                  :disabled="!canMigrateRow(scope.row, false)"
                  aria-label="结构+数据迁移"
                  @click="emit('table-action', scope.row.name, 'STRUCTURE_AND_DATA')"
                >
                  <el-icon><Grid /></el-icon>
                  <span class="row-action-plus">+</span>
                  <el-icon><Files /></el-icon>
                </el-button>
              </span>
            </el-tooltip>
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
import { computed, ref, watch } from 'vue'
import {
  CircleCheckFilled,
  CircleCloseFilled,
  Files,
  Grid,
  Histogram,
  Refresh,
  RemoveFilled,
  Right,
  WarningFilled,
} from '@element-plus/icons-vue'
import type { DbConnection, CompareResponse, CompareResultItem, CompareType, MigrationMode } from '@/types/db'
import ConnectionStatusDot from '@/components/db/ConnectionStatusDot.vue'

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
  sourceStatus: 'checking' | 'ok' | 'error' | 'unknown'
  targetStatus: 'checking' | 'ok' | 'error' | 'unknown'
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
const selectableTableNames = computed(() => tableRows.value.filter((row) => row.sourceExists).map((row) => row.name))
const selectedSelectableCount = computed(() => selectableTableNames.value
  .filter((name) => selectedTables.value.includes(name)).length)
const sameTarget = computed(() => Boolean(sourceConnectionId.value && sourceConnectionId.value === targetConnectionId.value
  && sourceDb.value && sourceDb.value === targetDb.value))
const sourceTotalSize = computed(() => totalSizeText(props.sourceBytes))
const targetTotalSize = computed(() => totalSizeText(props.targetBytes))
const sourceSizeLoaded = ref(false)
const targetSizeLoaded = ref(false)
watch(() => props.sourceBytes, () => { sourceSizeLoaded.value = true })
watch(() => props.targetBytes, () => { targetSizeLoaded.value = true })
watch([sourceConnectionId, sourceDb, () => props.sourceTables], () => { sourceSizeLoaded.value = false })
watch([targetConnectionId, targetDb, () => props.targetTables], () => { targetSizeLoaded.value = false })
const canCompare = computed(() => Boolean(sourceConnectionId.value && sourceDb.value && targetConnectionId.value
  && targetDb.value && selectedTables.value.length && !props.crossEngine && !sameTarget.value && !props.busyType
  && props.sourceStatus === 'ok' && props.targetStatus === 'ok'))

function toggleTable(name: string, checked: boolean): void {
  if (!props.sourceTables.includes(name)) return
  selectedTables.value = checked
    ? Array.from(new Set([...selectedTables.value, name]))
    : selectedTables.value.filter((item) => item !== name)
}

function toggleAll(checked: string | number | boolean): void {
  selectedTables.value = checked ? [...selectableTableNames.value] : []
}

function canMigrateRow(row: TableRow, requireTarget: boolean): boolean {
  return Boolean(!props.crossEngine && !sameTarget.value && props.sourceStatus === 'ok' && props.targetStatus === 'ok'
    && row.sourceExists
    && (!requireTarget || row.targetExists))
}

function existenceLabel(row: TableRow): string {
  if (row.sourceExists && row.targetExists) return '源库、目标库均存在'
  return row.sourceExists ? '源库存在，目标库不存在' : '目标库存在，源库不存在'
}

function existenceClass(row: TableRow): string {
  return row.sourceExists && row.targetExists ? 'is-both' : 'is-single'
}

function rowText(value?: number): string {
  return value === undefined || value === null ? '-' : value.toLocaleString()
}

function sizeText(value?: number): string {
  if (value === undefined || value === null) return '-'
  return value < 1024 * 1024 ? `${(value / 1024).toFixed(1)} KB` : `${(value / 1024 / 1024).toFixed(1)} MB`
}

function totalSizeText(values: Record<string, number | undefined>): string {
  const total = Object.values(values).reduce<number>((sum, value) => sum + (value ?? 0), 0)
  if (total < 1024) return `${total} B`
  const units = ['KB', 'MB', 'GB', 'TB']
  let size = total
  let unitIndex = -1
  do {
    size /= 1024
    unitIndex += 1
  } while (size >= 1024 && unitIndex < units.length - 1)
  return `${size.toFixed(1)} ${units[unitIndex]}`
}

function resultFor(table: string, type: CompareType): CompareResultItem | undefined {
  return props.results[type]?.items.find((item) => item.table === table)
}

function openDetail(table: string, type: CompareType): void {
  detailTable.value = table
  detailOpen.value = true
  void type
}

function typeLabel(type: CompareType): string {
  return ({ STRUCTURE: '表结构比对', ROW_COUNT: '行数比对', FULL_DATA: '完整数据比对' })[type]
}

function compareIcon(type: CompareType) {
  return ({ STRUCTURE: Grid, ROW_COUNT: Histogram, FULL_DATA: Files })[type]
}

function statusIcon(status?: string) {
  if (status === 'SAME') return CircleCheckFilled
  if (status === 'DIFFERENT') return WarningFilled
  if (status === 'UNSUPPORTED') return RemoveFilled
  if (status === 'ERROR') return CircleCloseFilled
  return undefined
}

function statusTooltip(type: CompareType, status?: string): string {
  return `${typeLabel(type)}：${statusLabel(status)}`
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
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 10px;
  align-items: center;
  color: var(--color-muted-foreground);
  font-size: 12px;
}

.endpoint-size-action {
  display: flex;
  gap: 10px;
  align-items: center;
  justify-self: start;
  min-width: 0;
}

.endpoint-action-primary {
  display: flex;
  gap: 10px;
  align-items: center;
  min-width: 0;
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

.compare-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.status-badges,
.row-actions {
  display: flex;
  flex-wrap: nowrap;
  gap: 6px;
  align-items: center;
}

.icon-action-wrap {
  display: inline-flex;
}

.existence-status {
  display: inline-flex;
  gap: 6px;
  align-items: center;
}

.existence-status.is-both {
  color: var(--color-success);
}

.existence-status.is-single {
  color: #b45309;
}

.existence-box {
  box-sizing: border-box;
  width: 15px;
  height: 15px;
  background: transparent;
  border: 1.5px dashed currentColor;
  border-radius: 3px;
  opacity: 0.6;
}

.existence-box.is-present {
  border-style: solid;
  background: currentColor;
  opacity: 1;
}

.status-badge {
  position: relative;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  padding: 0;
  color: var(--color-muted-foreground);
  cursor: pointer;
  background: var(--color-muted);
  border: 1px solid transparent;
  border-radius: 7px;
}

.status-badge:disabled {
  cursor: default;
  opacity: 0.65;
}

.status-badge.is-same { color: var(--color-success); background: #dcfce7; border-color: #86efac; }
.status-badge.is-different { color: #b45309; background: #fef3c7; border-color: #fcd34d; }
.status-badge.is-error { color: var(--color-destructive); background: #fee2e2; border-color: #fca5a5; }
.status-badge.is-unsupported { color: #475569; background: #e2e8f0; border-color: #cbd5e1; }

.status-type-icon {
  font-size: 16px;
}

.status-indicator {
  position: absolute;
  right: -4px;
  bottom: -4px;
  font-size: 13px;
  background: var(--color-background);
  border-radius: 50%;
}

.row-action-button {
  width: 28px;
  height: 28px;
  padding: 0;
}

.row-action-combo {
  width: 44px;
  gap: 1px;
}

.row-action-plus {
  font-size: 11px;
  font-weight: 700;
  line-height: 1;
}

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
  .endpoint-actions,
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
