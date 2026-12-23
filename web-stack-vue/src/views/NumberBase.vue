<template>
  <div class="tool-page">
    <header class="tool-hero">
      <div>
        <span class="tool-eyebrow">DEVELOPER TOOL</span>
        <h1 class="tool-title">进制转换</h1>
        <p class="tool-description">使用 BigInt 精确转换任意长度整数，同时输出二进制、八进制、十进制和十六进制结果。</p>
      </div>
      <span class="tool-meta">本地处理 · 数据不上传</span>
    </header>

    <section class="tool-workspace" aria-label="进制转换工作区">
      <article class="tool-panel">
        <header class="tool-panel-header">
          <h2 class="tool-panel-title">
            <el-icon aria-hidden="true"><Edit /></el-icon>
            输入
          </h2>
          <el-select v-model="sourceBase" class="base-select" aria-label="源进制">
            <el-option label="自动识别" value="auto" />
            <el-option label="二进制 (2)" :value="2" />
            <el-option label="八进制 (8)" :value="8" />
            <el-option label="十进制 (10)" :value="10" />
            <el-option label="十六进制 (16)" :value="16" />
            <el-option label="三十六进制 (36)" :value="36" />
          </el-select>
        </header>
        <div class="tool-panel-body">
          <el-input
            v-model="inputText"
            class="tool-textarea number-textarea"
            type="textarea"
            :placeholder="inputPlaceholder"
            aria-label="待转换数值"
            @input="result = null"
          />
          <div class="example-bar">
            <span>示例</span>
            <button type="button" @click="fillExample('23567')">十进制 23567</button>
            <button type="button" @click="fillExample('0x5C0F')">十六进制 0x5C0F</button>
            <button type="button" @click="fillExample('101110000001111')">二进制长数</button>
            <button type="button" @click="fillExample('755')">权限八进制 755</button>
          </div>
        </div>
      </article>

      <article class="tool-panel">
        <header class="tool-panel-header">
          <h2 class="tool-panel-title">
            <el-icon aria-hidden="true"><Refresh /></el-icon>
            转换结果
          </h2>
          <el-button plain :disabled="!result" @click="copyAll">
            <el-icon aria-hidden="true"><CopyDocument /></el-icon>
            复制全部
          </el-button>
        </header>
        <div class="tool-panel-body result-body">
          <div v-if="result" class="result-list" aria-live="polite">
            <article v-for="item in resultItems" :key="item.key" class="result-item">
              <div class="result-meta">
                <strong>{{ item.name }}</strong>
                <el-tag size="small" type="info">基数 {{ item.base }}</el-tag>
              </div>
              <div class="result-value-row">
                <code class="result-value">{{ item.value }}</code>
                <el-button
                  circle
                  plain
                  :aria-label="`复制${item.name}结果`"
                  @click="copyOne(item)"
                >
                  <el-icon aria-hidden="true"><CopyDocument /></el-icon>
                </el-button>
              </div>
            </article>
          </div>
          <div v-else class="tool-empty">
            <el-icon aria-hidden="true"><InfoFilled /></el-icon>
            <span>输入数值后点击转换，同时展示 2 / 8 / 10 / 16 进制结果</span>
          </div>
        </div>
      </article>
    </section>

    <div class="tool-toolbar">
      <el-button type="primary" :disabled="!inputText.trim()" @click="doConvert">
        <el-icon aria-hidden="true"><Sort /></el-icon>
        转换
      </el-button>
      <el-button plain :disabled="!result" @click="copyAll">
        <el-icon aria-hidden="true"><CopyDocument /></el-icon>
        复制全部
      </el-button>
      <el-button plain @click="clearAll">
        <el-icon aria-hidden="true"><Delete /></el-icon>
        清空
      </el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { CopyDocument, Delete, Edit, InfoFilled, Refresh, Sort } from '@element-plus/icons-vue'
import copyToClipboard from '@/utils/clipboard'
import { getErrorMessage } from '@/utils/errors'

type SourceBase = 'auto' | 2 | 8 | 10 | 16 | 36

interface BaseResult {
  bin: string
  oct: string
  dec: string
  hex: string
}

interface ResultItem {
  key: keyof BaseResult
  base: number
  name: string
  value: string
}

const DIGITS = '0123456789abcdefghijklmnopqrstuvwxyz'
const MAX_DIGITS = 5000

const inputText = ref('')
const sourceBase = ref<SourceBase>('auto')
const result = ref<BaseResult | null>(null)

const inputPlaceholder = computed(() => {
  if (sourceBase.value === 'auto') {
    return '输入数值，自动识别前缀：0x 十六进制 / 0b 二进制 / 0o 八进制，无前缀按十进制...'
  }
  const placeholders: Record<Exclude<SourceBase, 'auto'>, string> = {
    2: '输入二进制数，仅包含 0 和 1，如 101110000001111',
    8: '输入八进制数，仅包含 0-7，如 755',
    10: '输入十进制数，如 23567',
    16: '输入十六进制数，仅包含 0-9 和 a-f，如 5C0F',
    36: '输入三十六进制数，仅包含 0-9 和 a-z，如 zzz',
  }
  return placeholders[sourceBase.value]
})

const resultItems = computed<ResultItem[]>(() => {
  if (!result.value) {
    return []
  }
  return [
    { key: 'bin', base: 2, name: '二进制', value: result.value.bin },
    { key: 'oct', base: 8, name: '八进制', value: result.value.oct },
    { key: 'dec', base: 10, name: '十进制', value: result.value.dec },
    { key: 'hex', base: 16, name: '十六进制', value: result.value.hex },
  ]
})

function fillExample(text: string) {
  inputText.value = text
  result.value = null
  doConvert()
}

function doConvert() {
  try {
    let raw = inputText.value.trim()
    if (!raw) {
      return
    }

    let negative = false
    if (raw.startsWith('-')) {
      negative = true
      raw = raw.substring(1).trim()
    } else if (raw.startsWith('+')) {
      raw = raw.substring(1).trim()
    }
    if (!raw) {
      throw new Error('输入为空，无法解析')
    }

    const parsed = parseNumber(raw)
    const value = evaluateToBigInt(parsed.digits, parsed.base)
    const sign = negative && value !== BigInt(0) ? '-' : ''

    result.value = {
      bin: sign + bigIntToBase(value, 2),
      oct: sign + bigIntToBase(value, 8),
      dec: sign + bigIntToBase(value, 10),
      hex: sign + bigIntToBase(value, 16),
    }
    ElMessage.success('转换成功')
  } catch (error) {
    result.value = null
    ElMessage.error(`转换失败：${getErrorMessage(error, '输入格式不正确')}`)
  }
}

function parseNumber(raw: string): { digits: string; base: number } {
  let base: number = sourceBase.value === 'auto' ? 10 : sourceBase.value
  let body = raw

  if (sourceBase.value === 'auto') {
    const lower = raw.toLowerCase()
    if (lower.startsWith('0x')) {
      base = 16
      body = raw.substring(2)
    } else if (lower.startsWith('0b')) {
      base = 2
      body = raw.substring(2)
    } else if (lower.startsWith('0o')) {
      base = 8
      body = raw.substring(2)
    }
  } else {
    const prefixes: Partial<Record<number, string>> = { 2: '0b', 8: '0o', 16: '0x' }
    const prefix = prefixes[base]
    if (prefix && body.toLowerCase().startsWith(prefix)) {
      body = body.substring(2)
    }
  }

  body = body.toLowerCase()
  if (!body) {
    throw new Error('去掉前缀后没有有效数字')
  }
  if (body.length > MAX_DIGITS) {
    throw new Error(`数字过长，最多支持 ${MAX_DIGITS} 位`)
  }

  const validCharacters = DIGITS.slice(0, base)
  for (let index = 0; index < body.length; index += 1) {
    const character = body.charAt(index)
    if (!validCharacters.includes(character)) {
      throw new Error(`第 ${index + 1} 位 "${character}" 不是 ${base} 进制的合法字符`)
    }
  }

  return { digits: body.replace(/^0+/, '') || '0', base }
}

function evaluateToBigInt(digits: string, fromBase: number): bigint {
  const base = BigInt(fromBase)
  let value = BigInt(0)
  for (const character of digits) {
    value = value * base + BigInt(DIGITS.indexOf(character))
  }
  return value
}

function bigIntToBase(value: bigint, toBaseValue: number): string {
  if (value === BigInt(0)) {
    return '0'
  }

  const toBase = BigInt(toBaseValue)
  let current = value
  let output = ''
  while (current > BigInt(0)) {
    output = DIGITS.charAt(Number(current % toBase)) + output
    current /= toBase
  }
  return output
}

async function copyOne(item: ResultItem) {
  try {
    await copyToClipboard(item.value)
    ElMessage.success(`${item.name}已复制`)
  } catch {
    ElMessage.error('复制失败')
  }
}

async function copyAll() {
  if (!result.value) {
    ElMessage.warning('没有可复制的内容')
    return
  }

  const text = [
    `二进制: ${result.value.bin}`,
    `八进制: ${result.value.oct}`,
    `十进制: ${result.value.dec}`,
    `十六进制: ${result.value.hex}`,
  ].join('\n')

  try {
    await copyToClipboard(text)
    ElMessage.success('复制成功')
  } catch {
    ElMessage.error('复制失败')
  }
}

function clearAll() {
  inputText.value = ''
  result.value = null
  ElMessage.info('已清空')
}
</script>

<style scoped>
.base-select {
  width: 150px;
}

.number-textarea .el-textarea__inner {
  min-height: 330px !important;
}

.example-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 7px;
  padding-top: 12px;
  color: var(--color-muted-foreground);
  font-size: 12px;
}

.example-bar button {
  padding: 5px 9px;
  color: var(--color-accent);
  cursor: pointer;
  background: #f0f9ff;
  border: 1px solid #bae6fd;
  border-radius: 999px;
  transition: background-color 180ms ease, border-color 180ms ease;
}

.example-bar button:hover {
  background: #e0f2fe;
  border-color: #7dd3fc;
}

.result-body {
  min-height: 430px;
}

.result-list {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 12px;
  overflow-y: auto;
}

.result-item {
  overflow: hidden;
  border: 1px solid var(--color-border);
  border-radius: 10px;
}

.result-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 9px 12px;
  color: var(--color-primary);
  background: var(--color-background);
  border-bottom: 1px solid var(--color-border);
}

.result-value-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 12px;
  background: var(--color-primary);
}

.result-value {
  flex: 1;
  min-width: 0;
  color: #e2e8f0;
  font-family: Consolas, 'SFMono-Regular', Menlo, monospace;
  font-size: 13px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-all;
}

.result-value-row .el-button {
  flex: 0 0 auto;
  color: #e2e8f0;
  background: rgba(255, 255, 255, 0.08);
  border-color: rgba(255, 255, 255, 0.2);
}

@media (max-width: 640px) {
  .base-select {
    width: 100%;
  }
}
</style>
