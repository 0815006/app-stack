<template>
  <CodeWorkbench
    eyebrow="DEVELOPER TOOL"
    title="格式化 CSS"
    description="支持 CSS、SCSS、LESS 美化与 CSS 压缩，统一缩进与声明风格。所有处理均在当前浏览器内完成。"
    input-label="输入样式代码"
    output-label="格式化结果"
    input-placeholder="请输入 CSS / SCSS / LESS 代码..."
    empty-text="输入样式代码后点击格式化查看结果"
    :features="{ compact: true, indent: true, cssLanguage: true }"
    :formatter="formatCssText"
  />
</template>

<script setup lang="ts">
import CodeWorkbench from '@/components/tools/CodeWorkbench.vue'
import { formatCssText } from '@/utils/formatters'
</script>
