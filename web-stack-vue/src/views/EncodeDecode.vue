<template>
  <div class="tool-page">
    <header class="tool-hero">
      <div>
        <span class="tool-eyebrow">DEVELOPER TOOL</span>
        <h1 class="tool-title">编码解码</h1>
        <p class="tool-description">支持 Base64、URL、Unicode 与 Hex 编解码，Base64 还支持图片和自定义字符表。</p>
      </div>
      <span class="tool-meta">本地处理 · 数据不上传</span>
    </header>

    <section v-if="encodeType === 'base64'" class="base64-settings" aria-label="Base64 设置">
      <div class="settings-row">
        <span class="tool-field-label">字符表</span>
        <el-radio-group v-model="customBase64" @change="handleBase64ModeChange">
          <el-radio-button :value="false">标准 Base64</el-radio-button>
          <el-radio-button :value="true">自定义字符表</el-radio-button>
        </el-radio-group>
      </div>

      <div v-if="customBase64" class="settings-row settings-row--wrap">
        <el-select
          v-model="base64Preset"
          clearable
          placeholder="预设字符表"
          class="preset-select"
          aria-label="预设字符表"
          @change="applyPreset"
        >
          <el-option v-for="preset in presetList" :key="preset.name" :label="preset.name" :value="preset.name" />
        </el-select>
        <el-input
          v-model="base64Rules"
          class="rules-input"
          clearable
          placeholder="输入 64 个互不重复的自定义字符（不含 =）"
          aria-label="自定义 Base64 字符表"
          @input="outputText = ''"
        />
        <span class="rules-status" :class="base64Rules && !rulesError ? 'is-valid' : 'is-invalid'">
          {{ base64Rules ? (rulesError || '字符表校验通过') : '等待输入字符表' }}
        </span>
      </div>
    </section>

    <section class="tool-workspace" aria-label="编码解码工作区">
      <article class="tool-panel">
        <header class="tool-panel-header">
          <h2 class="tool-panel-title">
            <el-icon aria-hidden="true"><Edit /></el-icon>
            输入
          </h2>
          <el-button
            v-if="encodeType === 'base64' && !customBase64"
            plain
            @click="triggerFileInput"
          >
            <el-icon aria-hidden="true"><Upload /></el-icon>
            上传图片
          </el-button>
        </header>
        <div class="tool-panel-body">
          <input
            ref="imageInput"
            class="visually-hidden"
            type="file"
            accept="image/*"
            @change="handleImageSelect"
          />
          <el-input
            v-model="inputText"
            class="tool-textarea encode-textarea"
            type="textarea"
            :placeholder="inputPlaceholder"
            :disabled="Boolean(imageFile)"
            aria-label="待编码或待解码内容"
            @input="outputText = ''"
          />

          <div v-if="encodeType === 'base64' && imageFile" class="image-file">
            <img :src="imagePreviewUrl" alt="待编码图片预览" />
            <div class="image-file-info">
              <strong>{{ imageFileName }}</strong>
              <span>图片将转换为 Data URL</span>
            </div>
            <el-button circle plain aria-label="移除图片" @click="clearImage">
              <el-icon aria-hidden="true"><Close /></el-icon>
            </el-button>
          </div>
        </div>
      </article>

      <article class="tool-panel">
        <header class="tool-panel-header">
          <h2 class="tool-panel-title">
            <el-icon aria-hidden="true"><Refresh /></el-icon>
            结果
          </h2>
          <el-select v-model="encodeType" class="type-select" aria-label="编码类型" @change="handleTypeChange">
            <el-option label="Base64" value="base64" />
            <el-option label="URL" value="url" />
            <el-option label="Unicode" value="unicode" />
            <el-option label="Hex" value="hex" />
          </el-select>
        </header>
        <div class="tool-panel-body">
          <div v-if="isImageOutput" class="image-result" aria-live="polite">
            <img :src="outputText" alt="Base64 图片预览" />
            <p>Base64 图片编码结果</p>
          </div>
          <pre v-else-if="outputText" class="tool-output" aria-live="polite"><code>{{ outputText }}</code></pre>
          <div v-else class="tool-empty">
            <el-icon aria-hidden="true"><InfoFilled /></el-icon>
            <span>点击编码或解码按钮查看结果</span>
          </div>
        </div>
      </article>
    </section>

    <div class="tool-toolbar">
      <el-button type="primary" :disabled="!canEncode" @click="doEncode">
        <el-icon aria-hidden="true"><Lock /></el-icon>
        编码
      </el-button>
      <el-button type="warning" plain :disabled="!canDecode" @click="doDecode">
        <el-icon aria-hidden="true"><Key /></el-icon>
        解码
      </el-button>
      <el-button plain :disabled="!outputText" @click="copyOutput">
        <el-icon aria-hidden="true"><CopyDocument /></el-icon>
        复制结果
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
import {
  Close,
  CopyDocument,
  Delete,
  Edit,
  InfoFilled,
  Key,
  Lock,
  Refresh,
  Upload,
} from '@element-plus/icons-vue'
import copyToClipboard from '@/utils/clipboard'
import { getErrorMessage } from '@/utils/errors'
import {
  base64Decode,
  base64Encode,
  hexDecode,
  hexEncode,
  translateBase64,
  unicodeDecode,
  unicodeEncode,
} from '@/utils/encoding'

type EncodeType = 'base64' | 'url' | 'unicode' | 'hex'
type LastOperation = '' | 'encode' | 'decode'

interface Base64Preset {
  name: string
  alphabet: string
}

const inputText = ref('')
const outputText = ref('')
const encodeType = ref<EncodeType>('base64')
const customBase64 = ref(false)
const base64Rules = ref('')
const base64Preset = ref('')
const imageFile = ref<File | null>(null)
const imageFileName = ref('')
const imagePreviewUrl = ref('')
const imageInput = ref<HTMLInputElement | null>(null)
const lastOperation = ref<LastOperation>('')

const presetList: Base64Preset[] = [
  { name: 'URL-safe (RFC 4648)', alphabet: 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_' },
  { name: 'GCHQ 旋转表', alphabet: 'NOPQRSTUVWXYZABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyzabcdefghijklm0123456789+/' },
  { name: '随机乱序示例', alphabet: 'uLrdGq6B2TJPOSgKRbEti7U+VMZfeANaCnH4yWk9lcpFDQ/Iz3Xvhm0w1s5xoj8Y' },
]

const inputPlaceholder = computed(() => {
  const placeholders: Record<EncodeType, string> = {
    base64: customBase64.value
      ? '输入待编码文本（自定义字符表模式不支持图片），或粘贴自定义 Base64 字符串进行解码...'
      : '输入待编码的文本，或点击上方“上传图片”选择图片文件...',
    url: '输入待编码的文本，或粘贴 URL 编码字符串进行解码...',
    unicode: '输入待编码的文本，或粘贴 \\uXXXX 字符串进行解码...',
    hex: '输入待编码的文本，或粘贴十六进制字符串进行解码...',
  }
  return placeholders[encodeType.value]
})

const canEncode = computed(() => {
  if (encodeType.value === 'base64' && imageFile.value && !customBase64.value) {
    return true
  }
  return Boolean(inputText.value.trim())
})

const canDecode = computed(() => Boolean(inputText.value.trim()))

const rulesError = computed(() => {
  const rules = base64Rules.value
  if (!rules) {
    return '请输入 64 个自定义字符'
  }
  if (rules.length !== 64) {
    return `字符表长度为 ${rules.length}，必须恰好 64 个字符`
  }
  if (rules.includes('=')) {
    return '字符表不能包含填充符 ='
  }

  const seen = new Set<string>()
  for (const character of rules) {
    if (seen.has(character)) {
      return `字符表存在重复字符：${character}`
    }
    seen.add(character)
  }
  return ''
})

const isImageOutput = computed(() => Boolean(
  outputText.value
  && encodeType.value === 'base64'
  && lastOperation.value === 'decode'
  && outputText.value.startsWith('data:image/'),
))

function handleTypeChange() {
  outputText.value = ''
  clearImage()
}

function handleBase64ModeChange() {
  outputText.value = ''
  clearImage()
}

function applyPreset(name: string) {
  const preset = presetList.find((item) => item.name === name)
  if (preset) {
    base64Rules.value = preset.alphabet
    outputText.value = ''
  }
}

function triggerFileInput() {
  imageInput.value?.click()
}

function handleImageSelect(event: Event) {
  const target = event.target as HTMLInputElement
  const file = target.files?.[0]
  if (!file) {
    return
  }
  if (!file.type.startsWith('image/')) {
    ElMessage.warning('请选择图片文件')
    target.value = ''
    return
  }

  imageFile.value = file
  imageFileName.value = file.name
  inputText.value = ''
  outputText.value = ''

  const reader = new FileReader()
  reader.onload = (loadEvent) => {
    if (typeof loadEvent.target?.result === 'string') {
      imagePreviewUrl.value = loadEvent.target.result
    }
  }
  reader.readAsDataURL(file)
  target.value = ''
}

function clearImage() {
  imageFile.value = null
  imageFileName.value = ''
  imagePreviewUrl.value = ''
}

function doEncode() {
  try {
    if (encodeType.value === 'base64' && imageFile.value) {
      encodeImageToBase64(imageFile.value)
      return
    }
    if (!inputText.value.trim()) {
      return
    }

    switch (encodeType.value) {
      case 'base64':
        if (customBase64.value) {
          if (rulesError.value) {
            ElMessage.error(`自定义字符表不可用：${rulesError.value}`)
            return
          }
          outputText.value = translateBase64(base64Encode(inputText.value), base64Rules.value, false)
        } else {
          outputText.value = base64Encode(inputText.value)
        }
        break
      case 'url':
        outputText.value = encodeURIComponent(inputText.value)
        break
      case 'unicode':
        outputText.value = unicodeEncode(inputText.value)
        break
      case 'hex':
        outputText.value = hexEncode(inputText.value)
        break
    }
    lastOperation.value = 'encode'
    ElMessage.success('编码成功')
  } catch (error) {
    ElMessage.error(`编码失败：${getErrorMessage(error, '未知错误')}`)
  }
}

function encodeImageToBase64(file: File) {
  const reader = new FileReader()
  reader.onload = (event) => {
    if (typeof event.target?.result === 'string') {
      outputText.value = event.target.result
      lastOperation.value = 'encode'
      ElMessage.success('图片编码成功')
    }
  }
  reader.onerror = () => ElMessage.error('图片读取失败')
  reader.readAsDataURL(file)
}

function doDecode() {
  if (!inputText.value.trim()) {
    return
  }

  try {
    switch (encodeType.value) {
      case 'base64': {
        if (customBase64.value) {
          if (rulesError.value) {
            ElMessage.error(`自定义字符表不可用：${rulesError.value}`)
            return
          }
          const raw = inputText.value.replace(/\s/g, '')
          for (const character of raw) {
            if (character !== '=' && !base64Rules.value.includes(character)) {
              ElMessage.error(`输入包含字符表之外的字符：${character}`)
              return
            }
          }
          outputText.value = base64Decode(translateBase64(raw, base64Rules.value, true))
          break
        }

        let raw = inputText.value.trim()
        if (raw.startsWith('data:image/') && raw.includes(';base64,')) {
          outputText.value = raw
        } else {
          if (raw.includes(';base64,')) {
            raw = raw.split(';base64,')[1]
          }
          outputText.value = base64Decode(raw)
        }
        break
      }
      case 'url':
        outputText.value = decodeURIComponent(inputText.value)
        break
      case 'unicode': {
        const decoded = unicodeDecode(inputText.value)
        outputText.value = decoded
        if (decoded === inputText.value) {
          ElMessage.warning('未识别到 Unicode 转义序列（\\uXXXX），输出保持原样')
          lastOperation.value = 'decode'
          return
        }
        break
      }
      case 'hex':
        outputText.value = hexDecode(inputText.value)
        break
    }

    lastOperation.value = 'decode'
    ElMessage.success('解码成功')
  } catch (error) {
    ElMessage.error(`解码失败：${getErrorMessage(error, '输入格式不正确')}`)
  }
}

async function copyOutput() {
  if (!outputText.value) {
    ElMessage.warning('没有可复制的内容')
    return
  }
  try {
    await copyToClipboard(outputText.value)
    ElMessage.success('复制成功')
  } catch {
    ElMessage.error('复制失败')
  }
}

function clearAll() {
  inputText.value = ''
  outputText.value = ''
  lastOperation.value = ''
  clearImage()
  ElMessage.info('已清空')
}
</script>

<style scoped>
.base64-settings {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin-bottom: 16px;
  padding: 14px 16px;
  background: var(--color-card);
  border: 1px solid var(--color-border);
  border-radius: 12px;
}

.settings-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

.settings-row--wrap {
  flex-wrap: wrap;
}

.preset-select {
  width: 210px;
}

.rules-input {
  flex: 1;
  min-width: 280px;
}

.rules-status {
  font-size: 12px;
}

.rules-status.is-valid {
  color: var(--color-success);
}

.rules-status.is-invalid {
  color: var(--color-destructive);
}

.visually-hidden {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  margin: -1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
  white-space: nowrap;
  border: 0;
}

.encode-textarea .el-textarea__inner {
  min-height: 390px !important;
}

.image-file {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 12px;
  padding: 10px;
  background: var(--color-background);
  border: 1px solid var(--color-border);
  border-radius: 10px;
}

.image-file img,
.image-result img {
  max-width: 100%;
  object-fit: contain;
}

.image-file img {
  width: 64px;
  height: 64px;
  flex: 0 0 auto;
  border-radius: 8px;
}

.image-file-info {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
  gap: 4px;
}

.image-file-info strong {
  overflow: hidden;
  color: var(--color-primary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.image-file-info span {
  color: var(--color-muted-foreground);
  font-size: 12px;
}

.type-select {
  width: 130px;
}

.image-result {
  display: flex;
  flex: 1;
  align-items: center;
  justify-content: center;
  flex-direction: column;
  gap: 12px;
  min-height: 430px;
  padding: 18px;
  background: var(--color-background);
  border: 1px dashed #cbd5e1;
  border-radius: 10px;
}

.image-result img {
  max-height: 340px;
  border-radius: 8px;
}

.image-result p {
  margin: 0;
  color: var(--color-muted-foreground);
  font-size: 12px;
}

@media (max-width: 640px) {
  .settings-row {
    align-items: flex-start;
    flex-direction: column;
  }

  .preset-select,
  .rules-input,
  .type-select {
    width: 100%;
    min-width: 0;
  }
}
</style>
