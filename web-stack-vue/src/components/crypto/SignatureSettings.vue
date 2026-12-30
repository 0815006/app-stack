<template>
  <div class="signature-settings">
    <div class="signature-action-row">
      <label class="tool-field signature-algorithm-field">
        <span class="tool-field-label">签名算法</span>
        <el-select
          v-model="settings.algorithm"
          aria-label="数字签名算法"
          :disabled="generating"
          @change="emit('algorithm-change')"
        >
          <el-option label="RSA-PSS-SHA-256" value="RSA-PSS-SHA-256" />
          <el-option label="ECDSA P-256 / SHA-256" value="ECDSA-P-256" />
          <el-option label="Ed25519" value="Ed25519" />
        </el-select>
      </label>
      <div class="signature-generate-field">
        <span class="tool-field-label">密钥对</span>
        <el-button :loading="generating" :disabled="generating" @click="emit('generate')">
          <el-icon aria-hidden="true"><Key /></el-icon>
          {{ generating ? '正在生成...' : '生成签名密钥对' }}
        </el-button>
      </div>
      <p class="tool-help signature-hint">{{ algorithmHint }}</p>
    </div>

    <div class="tool-form-grid signature-key-grid">
      <label class="tool-field">
        <span class="tool-field-label">公钥</span>
        <el-input
          v-model="settings.publicKey"
          type="textarea"
          :rows="4"
          :disabled="generating"
          :aria-label="`${algorithmLabel}公钥`"
          :placeholder="publicKeyPlaceholder"
        />
      </label>
      <label class="tool-field">
        <span class="tool-field-label">私钥</span>
        <el-input
          v-model="settings.privateKey"
          type="textarea"
          :rows="4"
          :disabled="generating"
          :aria-label="`${algorithmLabel}私钥`"
          :placeholder="privateKeyPlaceholder"
        />
      </label>
    </div>

    <label class="tool-field">
      <span class="tool-field-label">待验证签名</span>
      <el-input
        v-model="settings.signatureInput"
        type="textarea"
        :rows="3"
        :disabled="generating"
        aria-label="待验证的数字签名"
        placeholder="验证时粘贴 Base64 签名；生成签名时无需填写"
        @input="emit('input-change')"
      />
      <span class="tool-help">所有签名统一使用 Base64 文本格式。</span>
    </label>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { Key } from '@element-plus/icons-vue'
import type { SignatureSettings } from './types'

defineProps<{ generating: boolean }>()
const emit = defineEmits<{
  (event: 'generate'): void
  (event: 'algorithm-change'): void
  (event: 'input-change'): void
}>()
const settings = defineModel<SignatureSettings>({ required: true })

const algorithmLabel = computed(() => {
  if (settings.value.algorithm === 'RSA-PSS-SHA-256') return 'RSA-PSS '
  if (settings.value.algorithm === 'ECDSA-P-256') return 'ECDSA P-256 '
  return 'Ed25519 '
})

const algorithmHint = computed(() => {
  if (settings.value.algorithm === 'RSA-PSS-SHA-256') {
    return '使用 RSA-PSS、SHA-256、MGF1-SHA-256 与 32 字节盐；密钥为 PEM 格式。'
  }
  if (settings.value.algorithm === 'ECDSA-P-256') {
    return '使用 P-256 与 SHA-256；公钥为 33 字节压缩点 Hex，私钥为 32 字节 Hex。'
  }
  return '使用 RFC 8032 Ed25519；公钥和私钥均为 32 字节 Hex。'
})

const publicKeyPlaceholder = computed(() => {
  if (settings.value.algorithm === 'RSA-PSS-SHA-256') {
    return '粘贴 PEM 公钥，或点击上方按钮生成\n-----BEGIN PUBLIC KEY-----'
  }
  if (settings.value.algorithm === 'ECDSA-P-256') return '粘贴 66 位 P-256 压缩公钥 Hex'
  return '粘贴 64 位 Ed25519 公钥 Hex'
})

const privateKeyPlaceholder = computed(() => {
  if (settings.value.algorithm === 'RSA-PSS-SHA-256') {
    return '粘贴 PEM 私钥，或点击上方按钮生成\n-----BEGIN PRIVATE KEY-----'
  }
  return '粘贴 64 位私钥 Hex，或点击上方按钮生成'
})
</script>

<style scoped>
.signature-settings {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.signature-action-row {
  display: flex;
  align-items: flex-end;
  gap: 14px;
}

.signature-algorithm-field {
  width: 290px;
}

.signature-algorithm-field :deep(.el-select) {
  width: 100%;
}

.signature-generate-field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.signature-hint {
  flex: 1;
  padding-bottom: 8px;
}

.signature-key-grid {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.signature-key-grid :deep(.el-textarea__inner) {
  font-family: Consolas, 'SFMono-Regular', Menlo, monospace;
  font-size: 12px;
  line-height: 1.55;
}

@media (max-width: 720px) {
  .signature-action-row {
    align-items: stretch;
    flex-direction: column;
  }

  .signature-algorithm-field {
    width: 100%;
  }

  .signature-hint {
    padding-bottom: 0;
  }
}

@media (max-width: 640px) {
  .signature-key-grid {
    grid-template-columns: 1fr;
  }
}
</style>
