<template>
  <CodeWorkbench
    eyebrow="DEVELOPER TOOL"
    title="格式化 YAML"
    description="校验 YAML 并按层级重新缩进，保留原有注释与文档结构。所有处理均在当前浏览器内完成。"
    input-label="输入 YAML"
    output-label="格式化结果"
    input-placeholder="请输入 YAML 字符串..."
    empty-text="输入 YAML 后点击格式化查看结果"
    :features="{ indent: true }"
    :formatter="formatYamlText"
  />
</template>

<script setup lang="ts">
import CodeWorkbench from '@/components/tools/CodeWorkbench.vue'
import { formatYamlText } from '@/utils/formatters'
</script>
