<template>
  <section class="db-card">
    <header class="db-card-header">
      <div>
        <h2>操作日志</h2>
        <p>导出与导入结果长期保留，失败原因仅展示脱敏摘要。</p>
      </div>
      <el-radio-group v-model="action" size="small" @change="handleFilter">
        <el-radio-button value="">全部</el-radio-button>
        <el-radio-button value="EXPORT">导出</el-radio-button>
        <el-radio-button value="IMPORT">导入</el-radio-button>
      </el-radio-group>
    </header>
    <el-table v-loading="loading" :data="logs" empty-text="暂无操作日志">
      <el-table-column prop="createTime" label="时间" min-width="170" />
      <el-table-column prop="action" label="动作" width="90">
        <template #default="scope"><el-tag size="small" effect="plain">{{ scope.row.action }}</el-tag></template>
      </el-table-column>
      <el-table-column prop="connectionAlias" label="连接" min-width="130" show-overflow-tooltip />
      <el-table-column prop="dbName" label="数据库" min-width="130" show-overflow-tooltip />
      <el-table-column prop="fileName" label="文件" min-width="190" show-overflow-tooltip />
      <el-table-column prop="rowCount" label="行数" width="110" align="right">
        <template #default="scope"><span class="numeric">{{ scope.row.rowCount?.toLocaleString() ?? '-' }}</span></template>
      </el-table-column>
      <el-table-column prop="status" label="状态" width="100">
        <template #default="scope">
          <el-tag :type="statusType(scope.row.status)" size="small">{{ statusText(scope.row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="durationMs" label="耗时" width="100" align="right">
        <template #default="scope"><span class="numeric">{{ duration(scope.row.durationMs) }}</span></template>
      </el-table-column>
      <el-table-column prop="errorMessage" label="说明" min-width="220" show-overflow-tooltip />
    </el-table>
    <div class="pagination-row">
      <el-pagination
        v-model:current-page="page"
        :page-size="size"
        :total="total"
        layout="total, prev, pager, next"
        @current-change="load"
      />
    </div>
  </section>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import type { BackupLog } from '@/types/db'
import { getBackupLogs } from '@/api/dbBackup'

const logs = ref<BackupLog[]>([])
const loading = ref(false)
const page = ref(1)
const size = ref(20)
const total = ref(0)
const action = ref<'' | 'EXPORT' | 'IMPORT'>('')

async function load(): Promise<void> {
  loading.value = true
  try {
    const response = await getBackupLogs(page.value, size.value, action.value || undefined)
    logs.value = response.items
    total.value = response.total
  } finally {
    loading.value = false
  }
}

function handleFilter(): void {
  page.value = 1
  void load()
}

function statusType(status: string): 'success' | 'danger' | 'warning' | 'info' {
  if (status === 'SUCCESS') return 'success'
  if (status === 'FAILED') return 'danger'
  if (status === 'RUNNING') return 'warning'
  return 'info'
}

function statusText(status: string): string {
  if (status === 'SUCCESS') return '成功'
  if (status === 'FAILED') return '失败'
  if (status === 'RUNNING') return '进行中'
  return status
}

function duration(value?: number): string {
  if (value === undefined || value === null) return '-'
  return value < 1000 ? `${value} ms` : `${(value / 1000).toFixed(1)} s`
}

onMounted(load)
defineExpose({ refresh: load })
</script>

<style scoped>
.numeric {
  font-variant-numeric: tabular-nums;
}

.pagination-row {
  display: flex;
  justify-content: flex-end;
  padding: 14px 16px 0;
}
</style>
