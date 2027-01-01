<template>
  <CodeWorkbench
    eyebrow="DEVELOPER TOOL"
    title="格式化 XML"
    description="校验 XML 结构并按层级格式化或压缩，保留声明、注释、CDATA 与文本内容。"
    input-label="输入 XML"
    output-label="格式化结果"
    input-placeholder="请输入 XML 字符串..."
    empty-text="输入 XML 后点击格式化查看结果"
    :features="{ compact: true, indent: true }"
    :formatter="formatXmlText"
  />
</template>

<script setup lang="ts">
import CodeWorkbench from '@/components/tools/CodeWorkbench.vue'
import { formatXmlText } from '@/utils/formatters'
</script>
