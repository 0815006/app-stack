<template>
  <CodeWorkbench
    eyebrow="DEVELOPER TOOL"
    title="格式化 Markdown"
    description="统一 Markdown 标题、列表、表格与代码块排版，保留段落换行风格。所有处理均在当前浏览器内完成。"
    input-label="输入 Markdown"
    output-label="格式化结果"
    input-placeholder="请输入 Markdown 文本..."
    empty-text="输入 Markdown 后点击格式化查看结果"
    :features="{ indent: true }"
    :formatter="formatMarkdownText"
  />
</template>

<script setup lang="ts">
import CodeWorkbench from '@/components/tools/CodeWorkbench.vue'
import { formatMarkdownText } from '@/utils/formatters'
</script>
