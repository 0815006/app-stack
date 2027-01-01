<template>
  <CodeWorkbench
    eyebrow="DEVELOPER TOOL"
    title="格式化 JSON"
    description="校验并格式化 JSON 文本，支持压缩、调整缩进宽度与按键名排序。所有处理均在当前浏览器内完成。"
    input-label="输入 JSON"
    output-label="格式化结果"
    input-placeholder="请输入 JSON 字符串..."
    empty-text="输入 JSON 后点击格式化查看结果"
    :features="{ compact: true, indent: true, sortKeys: true }"
    :formatter="formatJsonText"
  />
</template>

<script setup lang="ts">
import CodeWorkbench from '@/components/tools/CodeWorkbench.vue'
import { formatJsonText } from '@/utils/formatters'
</script>
