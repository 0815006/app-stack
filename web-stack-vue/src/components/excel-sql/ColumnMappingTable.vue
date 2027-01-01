<template>
  <div class="mapping-table">
    <el-table :data="modelValue" size="small" border max-height="420" row-key="sourceIndex">
      <el-table-column label="纳入" width="58" align="center">
        <template #default="{ row, $index }">
          <el-checkbox
            :model-value="row.include"
            :aria-label="`纳入字段 ${row.sourceHeader || row.targetName}`"
            @change="onIncludeChange($index, $event)"
          />
        </template>
      </el-table-column>
      <el-table-column label="原始列" min-width="120" show-overflow-tooltip>
        <template #default="{ row, $index }">
          <span class="source-name">{{ row.sourceHeader || `第 ${$index + 1} 列（无标题）` }}</span>
        </template>
      </el-table-column>
      <el-table-column label="目标字段名" min-width="170">
        <template #default="{ row, $index }">
          <el-input
            :model-value="row.targetName"
            size="small"
            :aria-label="`第 ${$index + 1} 列目标字段名`"
            placeholder="字段名"
            @input="onNameInput($index, $event)"
          />
        </template>
      </el-table-column>
      <template v-if="showType">
        <el-table-column label="类型" width="128">
          <template #default="{ row, $index }">
            <el-select
              :model-value="row.type"
              size="small"
              :aria-label="`第 ${$index + 1} 列类型`"
              @change="setType($index, $event)"
            >
              <el-option v-for="item in typeOptions" :key="item" :label="item" :value="item" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="类型参数" width="230">
          <template #default="{ row, $index }">
            <div v-if="row.type === 'VARCHAR'" class="param-editor">
              <span class="param-label">长度</span>
              <el-input-number
                :model-value="row.maxLength || 255"
                size="small"
                :min="1"
                :max="65535"
                :step="1"
                step-strictly
                :aria-label="`第 ${$index + 1} 列 VARCHAR 长度`"
                @change="setLength($index, $event)"
              />
            </div>
            <div v-else-if="row.type === 'DECIMAL'" class="param-editor">
              <span class="param-label">精度</span>
              <el-input-number
                :model-value="row.precision ?? 18"
                size="small"
                :min="1"
                :max="65"
                :step="1"
                step-strictly
                :aria-label="`第 ${$index + 1} 列 DECIMAL 精度`"
                @change="setPrecision($index, $event)"
              />
              <span class="param-label">小数</span>
              <el-input-number
                :model-value="row.scale ?? 2"
                size="small"
                :min="0"
                :max="30"
                :step="1"
                step-strictly
                :aria-label="`第 ${$index + 1} 列 DECIMAL 小数位`"
                @change="setScale($index, $event)"
              />
            </div>
            <span v-else class="type-detail">无需长度参数</span>
          </template>
        </el-table-column>
      </template>
      <el-table-column label="样本值" min-width="190" show-overflow-tooltip>
        <template #default="{ row }">
          <span class="sample-text">{{ sampleText(row.sourceIndex) }}</span>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script setup lang="ts">
import type { ColumnMapping, ColumnSqlType, SourceCell } from '@/utils/excelToSql'

const props = withDefaults(defineProps<{
  modelValue: ColumnMapping[]
  sampleRows: SourceCell[][]
  showType?: boolean
}>(), { showType: true })

const emit = defineEmits<{
  'update:modelValue': [value: ColumnMapping[]]
}>()

const typeOptions: ColumnSqlType[] = ['VARCHAR', 'TEXT', 'BIGINT', 'DECIMAL', 'DATE', 'DATETIME']

function patch(index: number, changes: Partial<ColumnMapping>): void {
  emit('update:modelValue', props.modelValue.map((item, itemIndex) => (
    itemIndex === index ? { ...item, ...changes } : { ...item }
  )))
}

function onIncludeChange(index: number, value: unknown): void {
  patch(index, { include: Boolean(value) })
}

function onNameInput(index: number, value: string): void {
  patch(index, { targetName: String(value ?? '') })
}

function setType(index: number, value: unknown): void {
  const type = value as ColumnSqlType
  const current = props.modelValue[index]
  if (type === 'VARCHAR') {
    patch(index, { type, maxLength: current.maxLength > 0 ? current.maxLength : 255 })
    return
  }
  if (type === 'DECIMAL') {
    const precision = current.precision ?? 18
    patch(index, { type, precision, scale: Math.min(current.scale ?? 2, precision) })
    return
  }
  patch(index, { type })
}

function setLength(index: number, value: unknown): void {
  patch(index, { maxLength: Number(value) })
}

function setPrecision(index: number, value: unknown): void {
  const precision = Number(value)
  const scale = Math.min(props.modelValue[index].scale ?? 2, precision)
  patch(index, { precision, scale })
}

function setScale(index: number, value: unknown): void {
  patch(index, { scale: Number(value) })
}

function sampleText(sourceIndex: number): string {
  const values: string[] = []
  for (const row of props.sampleRows) {
    const cell = row[sourceIndex]
    if (cell !== null && cell !== undefined && cell.trim() !== '') values.push(cell)
    if (values.length >= 3) break
  }
  const text = values.join(' · ')
  return text.length > 60 ? `${text.slice(0, 60)}…` : text || '（全为空）'
}
</script>

<style scoped>
.mapping-table { overflow: hidden; border: 1px solid var(--color-border); border-radius: 10px; }
.source-name { color: #334155; font-weight: 600; }
.type-detail { color: #7c3aed; font-size: 11px; }
.sample-text { color: #64748b; font-size: 12px; }
.param-editor { display: flex; align-items: center; gap: 4px; }
.param-label { flex: 0 0 auto; color: #64748b; font-size: 11px; }
.param-editor :deep(.el-input-number) { width: 86px; }
.param-editor :deep(.el-input-number__decrease),
.param-editor :deep(.el-input-number__increase) { display: none; }
.param-editor :deep(.el-input__wrapper) { padding: 0 6px; }
</style>

