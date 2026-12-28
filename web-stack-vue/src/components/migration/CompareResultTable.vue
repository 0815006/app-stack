<template>
  <div class="result-table">
    <el-empty v-if="!rows.length" description="尚未执行比对" :image-size="72" />
    <el-table v-else :data="rows" empty-text="暂无结果">
      <el-table-column prop="typeLabel" label="比对类型" width="110" />
      <el-table-column prop="table" label="表名" min-width="170" />
      <el-table-column label="状态" width="110">
        <template #default="scope">
          <el-tag :type="statusType(scope.row.status)" size="small">{{ statusLabel(scope.row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="源 / 目标行数" min-width="170" align="right">
        <template #default="scope">
          <span class="numeric">{{ rowCount(scope.row.sourceRows) }} / {{ rowCount(scope.row.targetRows) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="差异摘要" min-width="320" show-overflow-tooltip>
        <template #default="scope">{{ detail(scope.row) || '-' }}</template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { CompareResponse, CompareResultItem, CompareType } from '@/types/db'

const props = defineProps<{
  results: Partial<Record<CompareType, CompareResponse>>
}>()

const typeLabels: Record<CompareType, string> = {
  STRUCTURE: '表结构',
  ROW_COUNT: '行数',
  FULL_DATA: '完整数据',
}

interface ResultRow extends CompareResultItem {
  type: CompareType
  typeLabel: string
}

const rows = computed<ResultRow[]>(() => {
  const output: ResultRow[] = []
  const order: CompareType[] = ['STRUCTURE', 'ROW_COUNT', 'FULL_DATA']
  order.forEach((type) => {
    props.results[type]?.items.forEach((item) => output.push({ ...item, type, typeLabel: typeLabels[type] }))
  })
  return output
})

function detail(item: CompareResultItem): string {
  return [item.structureDiff, item.dataDiff, item.skipReason].filter(Boolean).join('；')
}

function rowCount(value?: number): string {
  return value === undefined || value === null ? '-' : value.toLocaleString()
}

function statusLabel(status: string): string {
  return ({ SAME: '一致', DIFFERENT: '存在差异', UNSUPPORTED: '不支持', ERROR: '失败' } as Record<string, string>)[status] || status
}

function statusType(status: string): 'success' | 'warning' | 'danger' | 'info' {
  if (status === 'SAME') return 'success'
  if (status === 'DIFFERENT') return 'warning'
  if (status === 'ERROR') return 'danger'
  return 'info'
}
</script>

<style scoped>
.numeric {
  font-variant-numeric: tabular-nums;
}
</style>
