<template>
  <div class="tool-page config-converter-page">
    <header class="tool-hero">
      <div>
        <span class="tool-eyebrow">CONFIG TOOL</span>
        <h1 class="tool-title">配置转换</h1>
        <p class="tool-description">
          在 XML 与 JSON 配置文件之间双向转换，支持属性、重复节点、数组与根元素配置。所有内容仅在当前浏览器内处理。
        </p>
      </div>
      <span class="tool-meta">本地处理 · 数据不上传</span>
    </header>

    <section class="tool-options" aria-label="配置转换选项">
      <div class="tool-option">
        <span class="tool-option-label">方向</span>
        <el-radio-group v-model="direction" size="small" aria-label="转换方向">
          <el-radio-button value="xml-to-json">XML → JSON</el-radio-button>
          <el-radio-button value="json-to-xml">JSON → XML</el-radio-button>
        </el-radio-group>
      </div>

      <div class="tool-option">
        <span class="tool-option-label">缩进</span>
        <el-select v-model="indent" size="small" class="tool-option-select" aria-label="缩进宽度">
          <el-option :value="2" label="2 空格" />
          <el-option :value="4" label="4 空格" />
        </el-select>
      </div>

      <el-checkbox v-if="direction === 'xml-to-json'" v-model="inferTypes" size="small">
        推断数字和布尔值
      </el-checkbox>

      <div v-if="direction === 'json-to-xml'" class="tool-option">
        <span class="tool-option-label">根元素</span>
        <el-input
          v-model="rootName"
          class="root-name-input"
          size="small"
          maxlength="64"
          placeholder="root"
          aria-label="多顶层字段使用的根元素名"
        />
      </div>

      <p class="conversion-hint">
        属性使用 <code>@属性名</code>，文本使用 <code>#text</code>，同名重复节点使用数组；暂不支持文本与子元素混排。
      </p>
    </section>

    <div
      v-if="errorMessage"
      ref="errorSummaryRef"
      class="conversion-error"
      role="alert"
      tabindex="-1"
    >
      <el-alert :title="errorMessage" type="error" :closable="false" show-icon />
    </div>

    <section class="tool-workspace" aria-label="配置转换工作区">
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
              :loading="converting"
              :disabled="!input.trim() || converting"
              @click="handleConvert"
            >
              <el-icon v-if="!converting" aria-hidden="true"><Switch /></el-icon>
              转换
            </el-button>
            <el-button plain :disabled="!output" @click="copyOutput">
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
import { computed, nextTick, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { CopyDocument, Document, Edit, Switch } from '@element-plus/icons-vue'
import copyToClipboard from '@/utils/clipboard'
import { convertConfigText } from '@/utils/configConverter'
import type { ConfigConversionDirection } from '@/utils/configConverter'
import { getErrorMessage } from '@/utils/errors'

const direction = ref<ConfigConversionDirection>('xml-to-json')
const indent = ref<2 | 4>(2)
const inferTypes = ref(false)
const rootName = ref('root')
const input = ref('')
const output = ref('')
const converting = ref(false)
const errorMessage = ref('')
const errorSummaryRef = ref<HTMLElement | null>(null)

const inputLabel = computed(() => direction.value === 'xml-to-json' ? '输入 XML' : '输入 JSON')
const outputLabel = computed(() => direction.value === 'xml-to-json' ? 'JSON 结果' : 'XML 结果')
const inputPlaceholder = computed(() =>
  direction.value === 'xml-to-json'
    ? '请输入 XML 配置内容...'
    : '请输入 JSON 配置内容...',
)
const emptyText = computed(() =>
  direction.value === 'xml-to-json'
    ? '输入 XML 后点击转换查看 JSON'
    : '输入 JSON 后点击转换查看 XML',
)

watch([input, direction, indent, inferTypes, rootName], () => {
  output.value = ''
  errorMessage.value = ''
})

async function showError(message: string) {
  errorMessage.value = message
  await nextTick()
  errorSummaryRef.value?.focus()
}

async function handleConvert() {
  if (converting.value) {
    return
  }
  if (!input.value.trim()) {
    await showError('请输入待转换内容')
    return
  }

  errorMessage.value = ''
  converting.value = true
  await nextTick()
  try {
    output.value = convertConfigText(input.value, {
      direction: direction.value,
      indent: indent.value,
      inferTypes: inferTypes.value,
      rootName: rootName.value,
    })
    ElMessage.success('转换成功')
  } catch (error) {
    output.value = ''
    await showError(getErrorMessage(error, '转换失败，请检查输入格式'))
  } finally {
    converting.value = false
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

<style scoped>
.root-name-input {
  width: 140px;
}

.conversion-hint {
  width: 100%;
  margin: 0;
  color: var(--color-muted-foreground);
  font-size: 12px;
  line-height: 1.6;
}

.conversion-hint code {
  padding: 1px 5px;
  color: var(--color-secondary);
  font-family: Consolas, 'SFMono-Regular', Menlo, monospace;
  background: var(--color-muted);
  border-radius: 4px;
}

.conversion-error {
  margin-bottom: 16px;
  border-radius: 10px;
}

@media (max-width: 640px) {
  .root-name-input {
    flex: 1;
    width: auto;
  }
}
</style>
