<template>
  <CodeWorkbench
    eyebrow="DEVELOPER TOOL"
    title="格式化 SQL"
    description="按所选数据库方言格式化 SQL，统一关键字大写并保留多条语句之间的间距。"
    input-label="输入 SQL"
    output-label="格式化结果"
    input-placeholder="请输入 SQL 字符串..."
    empty-text="输入 SQL 后点击格式化查看结果"
    :features="{ indent: true, sqlDialect: true }"
    :formatter="formatSqlText"
  />
</template>

<script setup lang="ts">
import CodeWorkbench from '@/components/tools/CodeWorkbench.vue'
import { formatSqlText } from '@/utils/formatters'
</script>
