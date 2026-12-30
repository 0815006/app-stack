<template>
  <div class="tool-form-grid kdf-grid">
    <label class="tool-field">
      <span class="tool-field-label">派生算法</span>
      <el-select v-model="settings.algorithm" aria-label="密钥派生算法" :disabled="disabled">
        <el-option label="PBKDF2-HMAC-SHA256" value="PBKDF2-HMAC-SHA256" />
        <el-option label="PBKDF2-HMAC-SHA512" value="PBKDF2-HMAC-SHA512" />
        <el-option label="Argon2id" value="Argon2id" />
      </el-select>
      <span class="tool-help">{{ algorithmDescription }}</span>
    </label>

    <label class="tool-field">
      <span class="tool-field-label">盐值</span>
      <el-input v-model="settings.salt" aria-label="密钥派生盐值" :disabled="disabled" />
      <span class="tool-help">按 UTF-8 编码后至少 8 字节，每个口令应使用独立随机盐。</span>
    </label>

    <label class="tool-field">
      <span class="tool-field-label">输出长度</span>
      <el-input-number
        v-model="settings.outputBytes"
        aria-label="派生密钥输出字节数"
        :min="1"
        :max="1024"
        :step="1"
        controls-position="right"
        :disabled="disabled"
      />
      <span class="tool-help">单位为字节，AES-256 需要 32 字节。</span>
    </label>

    <label v-if="settings.algorithm === 'Argon2id'" class="tool-field">
      <span class="tool-field-label">内存成本</span>
      <el-input-number
        v-model="settings.memoryKiB"
        aria-label="Argon2id 内存成本"
        :min="8192"
        :max="131072"
        :step="8192"
        controls-position="right"
        :disabled="disabled"
      />
      <span class="tool-help">
        单位为 KiB，最高 131072 KiB（128 MiB）；超过 65536 KiB 时可能占用大量内存。
      </span>
    </label>

    <label v-else class="tool-field">
      <span class="tool-field-label">迭代次数</span>
      <el-input-number
        v-model="settings.iterations"
        aria-label="PBKDF2 迭代次数"
        :min="1"
        :max="10000000"
        :step="10000"
        controls-position="right"
        :disabled="disabled"
      />
      <span class="tool-help">迭代次数越高越慢；示例值 600000 适合交互式口令派生。</span>
    </label>

    <label v-if="settings.algorithm === 'Argon2id'" class="tool-field">
      <span class="tool-field-label">时间成本</span>
      <el-input-number
        v-model="settings.timeCost"
        aria-label="Argon2id 时间成本"
        :min="1"
        :max="20"
        :step="1"
        controls-position="right"
        :disabled="disabled"
      />
      <span class="tool-help">计算轮数，示例值为 3。</span>
    </label>

    <label v-if="settings.algorithm === 'Argon2id'" class="tool-field">
      <span class="tool-field-label">并行度</span>
      <el-input-number
        v-model="settings.parallelism"
        aria-label="Argon2id 并行度"
        :min="1"
        :max="16"
        :step="1"
        controls-position="right"
        :disabled="disabled"
      />
      <span class="tool-help">并行通道数，示例值为 1。</span>
    </label>

    <label class="tool-field">
      <span class="tool-field-label">结果格式</span>
      <el-select v-model="settings.encoding" aria-label="派生密钥结果格式" :disabled="disabled">
        <el-option label="Hex" value="Hex" />
        <el-option label="Base64" value="Base64" />
      </el-select>
      <span class="tool-help">在对称加密或 HMAC 中选择相同密钥格式，即可直接使用结果。</span>
    </label>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { KdfSettings } from './types'

defineProps<{ disabled: boolean }>()
const settings = defineModel<KdfSettings>({ required: true })

const algorithmDescription = computed(() =>
  settings.value.algorithm === 'Argon2id'
    ? '内存困难型口令派生算法，需要同时配置内存、时间和并行度。'
    : '标准口令派生函数，使用 HMAC 迭代提高猜测成本。',
)
</script>

<style scoped>
.kdf-grid {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.kdf-grid :deep(.el-select),
.kdf-grid :deep(.el-input-number) {
  width: 100%;
}

@media (max-width: 980px) {
  .kdf-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .kdf-grid {
    grid-template-columns: 1fr;
  }
}
</style>
