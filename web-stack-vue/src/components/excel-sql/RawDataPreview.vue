<template>
  <div class="raw-preview">
    <div class="raw-preview-head">
      <span>原始数据预览</span>
      <span class="raw-hint">共 {{ rows.length }} 行 · 显示第 {{ startRow + 1 }}–{{ endRow }} 行</span>
    </div>
    <el-table
      v-if="previewRows.length"
      :data="previewRows"
      size="small"
      border
      max-height="260"
      :row-class-name="rowClass"
    >
      <el-table-column prop="rowNo" label="行号" width="58" fixed />
      <el-table-column
        v-for="column in colCount"
        :key="column"
        :label="`列 ${columnLabel(column - 1)}`"
        min-width="120"
        show-overflow-tooltip
      >
        <template #default="{ row }">
          {{ row.cells[column - 1] ?? '' }}
        </template>
      </el-table-column>
    </el-table>
    <p v-if="rows.length > limit || colCount > maxColumns" class="raw-tip">
      预览仅展示部分行列，导出使用全部有效数据。
    </p>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { SourceCell } from '@/utils/excelToSql'

interface PreviewRow {
  rowNo: number
  cells: SourceCell[]
  isHeader: boolean
}

const props = withDefaults(defineProps<{
  rows: SourceCell[][]
  headerRowIndex: number
  limit?: number
}>(), { limit: 8 })

const maxColumns = 30

const startRow = computed(() => {
  if (props.headerRowIndex < 0 || props.headerRowIndex < props.limit) return 0
  return Math.max(0, props.headerRowIndex - 2)
})
const endRow = computed(() => Math.min(props.rows.length, startRow.value + props.limit))
const colCount = computed(() => {
  let count = 0
  for (let index = startRow.value; index < endRow.value; index += 1) {
    count = Math.max(count, props.rows[index]?.length ?? 0)
  }
  return Math.min(maxColumns, count)
})
const previewRows = computed<PreviewRow[]>(() => {
  const list: PreviewRow[] = []
  for (let index = startRow.value; index < endRow.value; index += 1) {
    list.push({
      rowNo: index + 1,
      cells: props.rows[index] ?? [],
      isHeader: index === props.headerRowIndex,
    })
  }
  return list
})

function columnLabel(index: number): string {
  let value = index
  let label = ''
  while (value >= 0) {
    label = String.fromCharCode(65 + (value % 26)) + label
    value = Math.floor(value / 26) - 1
  }
  return label
}

function rowClass({ row }: { row: PreviewRow }): string {
  return row.isHeader ? 'is-header-row' : ''
}
</script>

<style scoped>
.raw-preview {
  overflow: hidden;
  border: 1px solid var(--color-border);
  border-radius: 10px;
}
.raw-preview-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 8px 10px;
  background: #f8fafc;
  border-bottom: 1px solid var(--color-border);
  color: #334155;
  font-size: 12px;
  font-weight: 700;
}
.raw-hint { color: #64748b; font-weight: 400; }
.raw-tip {
  margin: 0;
  padding: 6px 10px;
  color: #64748b;
  font-size: 11px;
  background: #f8fafc;
  border-top: 1px solid var(--color-border);
}
.raw-preview :deep(.is-header-row) {
  --el-table-tr-bg-color: #eff6ff;
  font-weight: 600;
}
</style>

