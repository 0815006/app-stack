<template>
  <CodeWorkbench
    eyebrow="DEVELOPER TOOL"
    title="格式化 HTML"
    description="按 DOM 层级格式化或压缩 HTML，兼容脚本、样式、预格式化文本、行内元素、模板与布尔属性。"
    input-label="输入 HTML"
    output-label="格式化结果"
    input-placeholder="请输入 HTML 代码..."
    empty-text="输入 HTML 后点击格式化查看结果"
    :features="{ compact: true, indent: true }"
    :formatter="formatHtmlText"
  />
</template>

<script setup lang="ts">
import CodeWorkbench from '@/components/tools/CodeWorkbench.vue'
import { formatHtmlText } from '@/utils/formatters'
</script>
