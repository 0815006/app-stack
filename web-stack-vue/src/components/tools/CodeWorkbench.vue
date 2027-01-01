<template>
  <div class="tool-page">
    <header class="tool-hero">
      <div>
        <span class="tool-eyebrow">{{ eyebrow }}</span>
        <h1 class="tool-title">{{ title }}</h1>
        <p class="tool-description">{{ description }}</p>
      </div>
      <span class="tool-meta">本地处理 · 数据不上传</span>
    </header>

    <section v-if="showOptions" class="tool-options" aria-label="格式化选项">
      <div v-if="features.compact" class="tool-option">
        <span class="tool-option-label">模式</span>
        <el-radio-group v-model="options.mode" size="small" aria-label="处理模式">
          <el-radio-button value="pretty">美化</el-radio-button>
          <el-radio-button value="compact">压缩</el-radio-button>
        </el-radio-group>
      </div>

      <div v-if="features.indent" class="tool-option">
        <span class="tool-option-label">缩进</span>
        <el-select v-model="options.indent" size="small" class="tool-option-select" aria-label="缩进宽度">
          <el-option :value="2" label="2 空格" />
          <el-option :value="4" label="4 空格" />
        </el-select>
      </div>

      <el-checkbox v-if="features.sortKeys" v-model="options.sortKeys" size="small">按键名排序</el-checkbox>

      <div v-if="features.sqlDialect" class="tool-option">
        <span class="tool-option-label">SQL 方言</span>
        <el-select v-model="options.sqlDialect" size="small" class="tool-option-select tool-option-select--wide" aria-label="SQL 方言">
          <el-option
            v-for="item in SQL_DIALECT_OPTIONS"
            :key="item.value"
            :value="item.value"
            :label="item.label"
          />
        </el-select>
      </div>

      <div v-if="features.cssLanguage" class="tool-option">
        <span class="tool-option-label">语法</span>
        <el-select v-model="options.cssLanguage" size="small" class="tool-option-select" aria-label="CSS 语法">
          <el-option
            v-for="item in CSS_LANGUAGE_OPTIONS"
            :key="item.value"
            :value="item.value"
            :label="item.label"
          />
        </el-select>
      </div>

      <div v-if="features.csvDelimiter" class="tool-option">
        <span class="tool-option-label">分隔符</span>
        <el-select v-model="options.csvDelimiter" size="small" class="tool-option-select tool-option-select--wide" aria-label="CSV 分隔符">
          <el-option
            v-for="item in CSV_DELIMITER_OPTIONS"
            :key="item.value"
            :value="item.value"
            :label="item.label"
          />
        </el-select>
      </div>
    </section>

    <section class="tool-workspace" :aria-label="`${title}工作区`">
      <article class="tool-panel">
        <header class="tool-panel-header">
          <h2 class="tool-panel-title">
            <el-icon aria-hidden="true"><Edit /></el-icon>
            {{ inputLabel }}
          </h2>
          <span class="tool-help">{{ input.length }} 个字符</span>
        </header>
        <div class="tool-panel-body">
          <el-input
            v-model="input"
            class="tool-textarea"
            type="textarea"
            :placeholder="inputPlaceholder"
            :aria-label="inputLabel"
            @input="output = ''"
          />
        </div>
      </article>

      <article class="tool-panel">
        <header class="tool-panel-header">
          <h2 class="tool-panel-title">
            <el-icon aria-hidden="true"><Document /></el-icon>
            {{ outputLabel }}
          </h2>
          <div class="tool-actions">
            <el-button
              type="primary"
              :loading="formatting"
              :disabled="!input.trim() || formatting"
              @click="handleFormat"
            >
              <el-icon v-if="!formatting" aria-hidden="true"><MagicStick /></el-icon>
              {{ actionLabel }}
            </el-button>
            <el-button
              plain
              :disabled="!output"
              @click="copyOutput"
            >
              <el-icon aria-hidden="true"><CopyDocument /></el-icon>
              复制
            </el-button>
          </div>
        </header>
        <div class="tool-panel-body">
          <pre v-if="output" class="tool-output" aria-live="polite"><code>{{ output }}</code></pre>
          <div v-else class="tool-empty">
            <el-icon aria-hidden="true"><Document /></el-icon>
            <span>{{ emptyText }}</span>
          </div>
        </div>
      </article>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { CopyDocument, Document, Edit, MagicStick } from '@element-plus/icons-vue'
import copyToClipboard from '@/utils/clipboard'
import { getErrorMessage } from '@/utils/errors'
import { DEFAULT_FORMAT_OPTIONS } from '@/utils/formatters'
import type { CssLanguage, CsvDelimiter, FormatOptions, SqlDialect } from '@/utils/formatters'

interface WorkbenchFeatures {
  compact?: boolean
  indent?: boolean
  sortKeys?: boolean
  sqlDialect?: boolean
  cssLanguage?: boolean
  csvDelimiter?: boolean
}

interface Props {
  eyebrow: string
  title: string
  description: string
  inputLabel: string
  outputLabel: string
  inputPlaceholder: string
  emptyText: string
  features?: WorkbenchFeatures
  formatter: (input: string, options: FormatOptions) => string | Promise<string>
}

const SQL_DIALECT_OPTIONS: Array<{ value: SqlDialect; label: string }> = [
  { value: 'mysql', label: 'MySQL' },
  { value: 'mariadb', label: 'MariaDB' },
  { value: 'postgresql', label: 'PostgreSQL' },
  { value: 'sqlite', label: 'SQLite' },
  { value: 'transactsql', label: 'SQL Server' },
  { value: 'plsql', label: 'Oracle' },
  { value: 'bigquery', label: 'BigQuery' },
  { value: 'snowflake', label: 'Snowflake' },
  { value: 'hive', label: 'Hive' },
  { value: 'clickhouse', label: 'ClickHouse' },
]

const CSS_LANGUAGE_OPTIONS: Array<{ value: CssLanguage; label: string }> = [
  { value: 'css', label: 'CSS' },
  { value: 'scss', label: 'SCSS' },
  { value: 'less', label: 'LESS' },
]

const CSV_DELIMITER_OPTIONS: Array<{ value: CsvDelimiter; label: string }> = [
  { value: ',', label: '逗号 ( , )' },
  { value: '\t', label: '制表符 (Tab)' },
  { value: ';', label: '分号 ( ; )' },
]

const props = withDefaults(defineProps<Props>(), { features: () => ({}) })
const input = ref('')
const output = ref('')
const formatting = ref(false)
const options = reactive<FormatOptions>({ ...DEFAULT_FORMAT_OPTIONS })

const showOptions = computed(() => Boolean(
  props.features.compact
  || props.features.indent
  || props.features.sortKeys
  || props.features.sqlDialect
  || props.features.cssLanguage
  || props.features.csvDelimiter,
))

const actionLabel = computed(() =>
  props.features.compact && options.mode === 'compact' ? '压缩' : '格式化')

watch(options, () => {
  output.value = ''
})

async function handleFormat() {
  if (formatting.value) {
    return
  }
  if (!input.value.trim()) {
    ElMessage.warning('请输入待处理内容')
    return
  }

  const source = input.value
  formatting.value = true
  try {
    const result = await props.formatter(source, options)
    if (input.value !== source) {
      return
    }
    output.value = result
    ElMessage.success(options.mode === 'compact' && props.features.compact ? '压缩成功' : '格式化成功')
  } catch (error) {
    output.value = ''
    ElMessage.error(getErrorMessage(error, '格式化失败，请检查输入格式'))
  } finally {
    formatting.value = false
  }
}

async function copyOutput() {
  if (!output.value) {
    ElMessage.warning('没有可复制的内容')
    return
  }

  try {
    await copyToClipboard(output.value)
    ElMessage.success('复制成功')
  } catch {
    ElMessage.error('复制失败')
  }
}
</script>
