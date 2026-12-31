<template>
  <div class="export-bar">
    <div class="export-copy">
      <strong>导出导图</strong>
      <span>导出不会修改当前云端文件</span>
    </div>
    <div class="export-actions">
      <el-select v-model="format" size="small" aria-label="选择导出格式" :disabled="disabled || busy">
        <el-option v-for="item in formats" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-button
        type="primary"
        size="small"
        :loading="busy"
        :disabled="disabled || busy"
        @click="emit('export', format)"
      >
        <el-icon aria-hidden="true"><Download /></el-icon>
        导出 {{ format.toUpperCase() }}
      </el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { Download } from '@element-plus/icons-vue'

defineProps<{
  disabled: boolean
  busy: boolean
}>()

const emit = defineEmits<{
  export: [format: string]
}>()

const formats = [
  { value: 'xmind', label: 'XMind 文件 (.xmind)' },
  { value: 'png', label: 'PNG 图片 (.png)' },
  { value: 'svg', label: 'SVG 矢量图 (.svg)' },
  { value: 'pdf', label: 'PDF 文档 (.pdf)' },
  { value: 'json', label: 'JSON 数据 (.json)' },
  { value: 'md', label: 'Markdown (.md)' },
  { value: 'txt', label: '纯文本 (.txt)' },
]

const format = ref('xmind')
</script>

<style scoped>
.export-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 11px 14px;
  background: var(--color-background);
  border-top: 1px solid var(--color-border);
}

.export-copy {
  display: flex;
  flex-direction: column;
  min-width: 0;
  gap: 2px;
}

.export-copy strong {
  color: var(--color-secondary);
  font-size: 12px;
}

.export-copy span {
  color: var(--color-muted-foreground);
  font-size: 11px;
}

.export-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.export-actions .el-select {
  width: 180px;
}

@media (max-width: 640px) {
  .export-bar {
    align-items: stretch;
    flex-direction: column;
  }

  .export-actions,
  .export-actions .el-select {
    width: 100%;
  }
}
</style>
