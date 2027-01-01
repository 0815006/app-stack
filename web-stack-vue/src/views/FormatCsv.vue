<template>
  <CodeWorkbench
    eyebrow="DEVELOPER TOOL"
    title="格式化 CSV"
    description="校验并统一 CSV 引号写法，按列对齐便于阅读；压缩模式去除对齐空白。对齐空白仅用于阅读，严格解析时请使用压缩结果。"
    input-label="输入 CSV"
    output-label="格式化结果"
    input-placeholder="请输入 CSV 文本，支持逗号、制表符或分号分隔..."
    empty-text="输入 CSV 后点击格式化查看结果"
    :features="{ compact: true, csvDelimiter: true }"
    :formatter="formatCsvText"
  />
</template>

<script setup lang="ts">
import CodeWorkbench from '@/components/tools/CodeWorkbench.vue'
import { formatCsvText } from '@/utils/formatters'
</script>
