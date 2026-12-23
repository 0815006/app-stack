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
              :disabled="!input.trim()"
              @click="handleFormat"
            >
              <el-icon aria-hidden="true"><MagicStick /></el-icon>
              格式化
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
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { CopyDocument, Document, Edit, MagicStick } from '@element-plus/icons-vue'
import copyToClipboard from '@/utils/clipboard'
import { getErrorMessage } from '@/utils/errors'

interface Props {
  eyebrow: string
  title: string
  description: string
  inputLabel: string
  outputLabel: string
  inputPlaceholder: string
  emptyText: string
  formatter: (input: string) => string
}

const props = defineProps<Props>()
const input = ref('')
const output = ref('')

function handleFormat() {
  if (!input.value.trim()) {
    ElMessage.warning('请输入待处理内容')
    return
  }

  try {
    output.value = props.formatter(input.value)
    ElMessage.success('格式化成功')
  } catch (error) {
    output.value = ''
    ElMessage.error(getErrorMessage(error, '格式化失败，请检查输入格式'))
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
