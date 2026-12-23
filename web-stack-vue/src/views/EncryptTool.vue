<template>
  <div class="tool-page encrypt-page">
    <header class="tool-hero">
      <div>
        <span class="tool-eyebrow">SECURITY TOOLKIT</span>
        <h1 class="tool-title">加密解密</h1>
        <p class="tool-description">
          支持常用对称加密、RSA 非对称加密、哈希摘要与 HMAC。所有数据仅在当前浏览器内处理。
        </p>
      </div>
      <span class="tool-meta">本地处理 · 数据不上传</span>
    </header>

    <section class="encrypt-settings" aria-label="加密工具设置">
      <div class="settings-heading">
        <div>
          <h2 class="settings-title">选择能力</h2>
          <p class="tool-help">切换类型会清空当前输入和结果，密钥设置会保留。</p>
        </div>
        <el-radio-group v-model="activeType" class="type-switch" @change="handleTypeChange">
          <el-radio-button value="symmetric">对称加密</el-radio-button>
          <el-radio-button value="asymmetric">非对称加密</el-radio-button>
          <el-radio-button value="hash">哈希摘要</el-radio-button>
        </el-radio-group>
      </div>

      <div v-if="activeType === 'symmetric'" class="tool-form-grid parameter-grid">
        <label class="tool-field">
          <span class="tool-field-label">加密算法</span>
          <el-select v-model="encryptAlgorithm" aria-label="加密算法" @change="handleAlgorithmChange">
            <el-option label="AES" value="AES" />
            <el-option label="DES" value="DES" />
            <el-option label="3DES" value="TripleDES" />
            <el-option label="RC4" value="RC4" />
          </el-select>
          <span class="tool-help">{{ algorithmDesc }}</span>
        </label>

        <label v-if="encryptAlgorithm !== 'RC4'" class="tool-field">
          <span class="tool-field-label">加密模式</span>
          <el-select v-model="encryptMode" aria-label="加密模式" @change="clearOutput">
            <el-option v-for="mode in availableModes" :key="mode" :label="mode" :value="mode" />
          </el-select>
          <span class="tool-help">{{ modeDesc }}</span>
        </label>

        <label class="tool-field">
          <span class="tool-field-label">密钥</span>
          <el-input
            v-model="encryptKey"
            aria-label="对称加密密钥"
            placeholder="加解密使用同一密钥"
            @input="clearOutput"
          />
          <span class="tool-help">加解密双方必须持有相同密钥，请勿在不受信任环境使用示例值。</span>
        </label>

        <label v-if="showIV" class="tool-field">
          <span class="tool-field-label">IV 偏移量</span>
          <el-input
            v-model="encryptIV"
            aria-label="IV 偏移量"
            :placeholder="ivPlaceholder"
            @input="clearOutput"
          />
          <span class="tool-help">{{ ivDesc }}</span>
        </label>

        <label class="tool-field">
          <span class="tool-field-label">输出格式</span>
          <el-select v-model="encryptOutputFormat" aria-label="密文输出格式" @change="clearOutput">
            <el-option label="Base64" value="Base64" />
            <el-option label="Hex" value="Hex" />
          </el-select>
          <span class="tool-help">密文直接输出，不添加 OpenSSL Salted__ 包装；解密时自动识别 Hex 或 Base64。</span>
        </label>
      </div>

      <div v-else-if="activeType === 'asymmetric'" class="asymmetric-settings">
        <div class="rsa-action-row">
          <label class="tool-field rsa-algorithm-field">
            <span class="tool-field-label">加密算法</span>
            <el-select v-model="rsaAlgorithm" aria-label="非对称加密算法">
              <el-option label="RSA-OAEP" value="RSA-OAEP" />
            </el-select>
          </label>
          <div class="rsa-generate-field">
            <span class="tool-field-label">密钥对</span>
            <el-button :loading="rsaGenerating" @click="generateRsaKeyPair">
              <el-icon aria-hidden="true"><Key /></el-icon>
              {{ rsaGenerating ? '正在生成...' : '生成 RSA 密钥对（2048 位）' }}
            </el-button>
          </div>
          <p class="tool-help rsa-hint">
            优先使用 Web Crypto，环境不支持时自动降级。RSA-2048 OAEP 单次最多加密 190 字节（约 63 个中文字）。
          </p>
        </div>

        <div class="tool-form-grid rsa-key-grid">
          <label class="tool-field">
            <span class="tool-field-label">公钥</span>
            <el-input
              v-model="rsaPublicKey"
              type="textarea"
              :rows="4"
              aria-label="RSA 公钥"
              placeholder="粘贴 PEM 公钥，或点击上方按钮生成&#10;-----BEGIN PUBLIC KEY-----"
              @input="clearOutput"
            />
          </label>
          <label class="tool-field">
            <span class="tool-field-label">私钥</span>
            <el-input
              v-model="rsaPrivateKey"
              type="textarea"
              :rows="4"
              aria-label="RSA 私钥"
              placeholder="粘贴 PEM 私钥，或点击上方按钮生成&#10;-----BEGIN PRIVATE KEY-----"
              @input="clearOutput"
            />
          </label>
        </div>
      </div>

      <div v-else class="tool-form-grid parameter-grid">
        <label class="tool-field">
          <span class="tool-field-label">摘要算法</span>
          <el-select v-model="hashAlgorithm" aria-label="哈希摘要算法" @change="handleHashAlgorithmChange">
            <el-option label="MD5" value="MD5" />
            <el-option label="SHA-1" value="SHA1" />
            <el-option label="SHA-256" value="SHA256" />
            <el-option label="SHA-512" value="SHA512" />
            <el-option label="HMAC-SHA256" value="HMAC-SHA256" />
            <el-option label="HMAC-SHA512" value="HMAC-SHA512" />
          </el-select>
          <span class="tool-help">{{ hashDesc }}</span>
        </label>

        <label v-if="isHmac" class="tool-field">
          <span class="tool-field-label">HMAC 密钥</span>
          <el-input
            v-model="hashKey"
            aria-label="HMAC 密钥"
            placeholder="请输入 HMAC 密钥"
            @input="clearOutput"
          />
          <span class="tool-help">HMAC 使用共享密钥同时校验消息完整性与来源。</span>
        </label>
      </div>
    </section>

    <section class="tool-workspace" aria-label="加密解密工作区">
      <article class="tool-panel">
        <header class="tool-panel-header">
          <h2 class="tool-panel-title">
            <el-icon aria-hidden="true"><Edit /></el-icon>
            输入
          </h2>
          <span class="tool-help">{{ inputText.length }} 个字符</span>
        </header>
        <div class="tool-panel-body">
          <el-input
            v-model="inputText"
            class="tool-textarea encrypt-textarea"
            type="textarea"
            :placeholder="inputPlaceholder"
            aria-label="待处理内容"
            @input="clearOutput"
          />
        </div>
      </article>

      <article class="tool-panel">
        <header class="tool-panel-header">
          <h2 class="tool-panel-title">
            <el-icon aria-hidden="true"><Document /></el-icon>
            {{ outputTitle }}
          </h2>
          <el-button plain :disabled="!outputText" @click="copyOutput">
            <el-icon aria-hidden="true"><CopyDocument /></el-icon>
            复制
          </el-button>
        </header>
        <div class="tool-panel-body">
          <pre v-if="outputText" class="tool-output" aria-live="polite"><code>{{ outputText }}</code></pre>
          <div v-else class="tool-empty">
            <el-icon aria-hidden="true"><Lock /></el-icon>
            <span>输入内容并执行操作后查看结果</span>
          </div>
        </div>
      </article>
    </section>

    <div class="tool-toolbar">
      <template v-if="activeType === 'symmetric'">
        <el-button type="primary" :disabled="!canSymmetric" @click="doSymmetricEncrypt">
          <el-icon aria-hidden="true"><Lock /></el-icon>
          加密
        </el-button>
        <el-button type="warning" plain :disabled="!canSymmetric" @click="doSymmetricDecrypt">
          <el-icon aria-hidden="true"><Unlock /></el-icon>
          解密
        </el-button>
      </template>
      <template v-else-if="activeType === 'asymmetric'">
        <el-button type="primary" :disabled="!canRsaEncrypt" @click="doRsaEncrypt">
          <el-icon aria-hidden="true"><Lock /></el-icon>
          公钥加密
        </el-button>
        <el-button type="warning" plain :disabled="!canRsaDecrypt" @click="doRsaDecrypt">
          <el-icon aria-hidden="true"><Unlock /></el-icon>
          私钥解密
        </el-button>
      </template>
      <el-button v-else type="primary" :disabled="!canHash" @click="doHash">
        <el-icon aria-hidden="true"><MagicStick /></el-icon>
        计算摘要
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
  CopyDocument,
  Delete,
  Document,
  Edit,
  Key,
  Lock,
  MagicStick,
  Unlock,
} from '@element-plus/icons-vue'
import CryptoJS from 'crypto-js'
import JSEncrypt from 'jsencrypt'
import copyToClipboard from '@/utils/clipboard'
import { getErrorMessage } from '@/utils/errors'

type ActiveType = 'symmetric' | 'asymmetric' | 'hash'
type SymmetricAlgorithm = 'AES' | 'DES' | 'TripleDES' | 'RC4'
type CipherMode = 'CBC' | 'ECB' | 'CTR' | 'CFB'
type OutputFormat = 'Base64' | 'Hex'
type HashAlgorithm = 'MD5' | 'SHA1' | 'SHA256' | 'SHA512' | 'HMAC-SHA256' | 'HMAC-SHA512'

interface AlgorithmDefaults {
  key: string
  iv: string
}

interface CryptoConfig {
  key: CryptoJS.lib.WordArray
  config: {
    mode: typeof CryptoJS.mode.CBC
    padding: typeof CryptoJS.pad.Pkcs7
    iv?: CryptoJS.lib.WordArray
  }
}

const activeType = ref<ActiveType>('symmetric')
const inputText = ref('')
const outputText = ref('')

const encryptKey = ref('StackDemoAesKey1')
const encryptIV = ref('StackDemoIv00001')
const encryptAlgorithm = ref<SymmetricAlgorithm>('AES')
const encryptMode = ref<CipherMode>('CBC')
const encryptOutputFormat = ref<OutputFormat>('Base64')

const rsaAlgorithm = ref<'RSA-OAEP'>('RSA-OAEP')
const rsaPublicKey = ref('')
const rsaPrivateKey = ref('')
const rsaGenerating = ref(false)

const hashAlgorithm = ref<HashAlgorithm>('SHA256')
const hashKey = ref('stack-demo-hmac-key')

const algorithmDefaults: Record<SymmetricAlgorithm, AlgorithmDefaults> = {
  AES: { key: 'StackDemoAesKey1', iv: 'StackDemoIv00001' },
  DES: { key: 'StackD01', iv: 'StackIv1' },
  TripleDES: { key: 'StackDemo3DesKey24Byte!!', iv: 'StackIv1' },
  RC4: { key: 'StackDemoRc4Key01', iv: '' },
}

const algorithmDescriptions: Record<SymmetricAlgorithm, string> = {
  AES: '常用对称加密标准，安全性与性能均衡。',
  DES: '老旧标准，56 位密钥已不安全，仅用于兼容旧系统。',
  TripleDES: 'DES 的增强版本，通过三次处理提高兼容场景下的安全性。',
  RC4: '流加密算法，速度快但安全性已不足，仅用于兼容旧系统。',
}

const modeDescriptions: Record<CipherMode, string> = {
  CBC: '密文分组链接模式，前后分组相关，需要 IV。',
  ECB: '电子密码本模式，相同明文会产生相同密文，不建议用于新系统。',
  CTR: '计数器模式，可并行计算，需要 Nonce 与计数器初始值。',
  CFB: '密文反馈模式，适合流式加密，需要 IV。',
}

const hashDescriptions: Record<HashAlgorithm, string> = {
  MD5: '128 位哈希，已不安全，仅适合非安全场景的完整性校验。',
  SHA1: '160 位哈希，已被淘汰，不建议用于安全用途。',
  SHA256: '256 位哈希，常用的安全摘要算法。',
  SHA512: '512 位哈希，安全强度更高。',
  'HMAC-SHA256': '带密钥的 SHA-256，用于消息认证与完整性校验。',
  'HMAC-SHA512': '带密钥的 SHA-512，用于消息认证与完整性校验。',
}

const availableModes = computed<CipherMode[]>(() =>
  encryptAlgorithm.value === 'AES' ? ['CBC', 'ECB', 'CTR', 'CFB'] : ['CBC', 'ECB'],
)
const showIV = computed(() =>
  encryptAlgorithm.value !== 'RC4' && encryptMode.value !== 'ECB',
)
const ivPlaceholder = computed(() =>
  encryptMode.value === 'CTR' ? 'Nonce 计数器初始值（16 字节）' : '初始向量（16 字节）',
)
const ivDesc = computed(() =>
  encryptMode.value === 'CTR'
    ? '计数器初始值，解密时需使用相同 Nonce。'
    : '初始向量，解密时需使用相同 IV；建议每次加密更换。',
)
const algorithmDesc = computed(() => algorithmDescriptions[encryptAlgorithm.value])
const modeDesc = computed(() => modeDescriptions[encryptMode.value])
const isHmac = computed(() => hashAlgorithm.value.startsWith('HMAC-'))
const hashDesc = computed(() => hashDescriptions[hashAlgorithm.value])
const outputTitle = computed(() =>
  activeType.value === 'hash' ? `${hashAlgorithm.value.replace('HMAC-', '')} 结果` : '结果',
)
const inputPlaceholder = computed(() => {
  if (activeType.value === 'symmetric') return '输入待加密的明文，或待解密的 Hex / Base64 密文...'
  if (activeType.value === 'asymmetric') return '输入待加密的明文，或待解密的 Base64 密文...'
  return '输入待计算摘要的文本内容...'
})

const canSymmetric = computed(() => Boolean(encryptKey.value.trim() && inputText.value.trim()))
const canRsaEncrypt = computed(() => Boolean(rsaPublicKey.value.trim() && inputText.value.trim()))
const canRsaDecrypt = computed(() => Boolean(rsaPrivateKey.value.trim() && inputText.value.trim()))
const canHash = computed(() =>
  Boolean(inputText.value.trim()) && (!isHmac.value || Boolean(hashKey.value.trim())),
)

function clearOutput() {
  outputText.value = ''
}

function handleTypeChange() {
  inputText.value = ''
  outputText.value = ''
}

function handleAlgorithmChange() {
  const defaults = algorithmDefaults[encryptAlgorithm.value]
  encryptKey.value = defaults.key
  encryptIV.value = defaults.iv
  encryptMode.value = 'CBC'
  outputText.value = ''
}

function handleHashAlgorithmChange() {
  if (isHmac.value && !hashKey.value.trim()) {
    hashKey.value = 'stack-demo-hmac-key'
  }
  outputText.value = ''
}

function getCryptoConfig(): CryptoConfig {
  const modeMap: Record<CipherMode, typeof CryptoJS.mode.CBC> = {
    CBC: CryptoJS.mode.CBC,
    ECB: CryptoJS.mode.ECB,
    CTR: CryptoJS.mode.CTR,
    CFB: CryptoJS.mode.CFB,
  }
  const key = CryptoJS.enc.Utf8.parse(encryptKey.value)
  const config: CryptoConfig['config'] = {
    mode: modeMap[encryptMode.value],
    padding: CryptoJS.pad.Pkcs7,
  }
  if (showIV.value && encryptIV.value.trim()) {
    config.iv = CryptoJS.enc.Utf8.parse(encryptIV.value)
  }
  return { key, config }
}

function doSymmetricEncrypt() {
  if (!encryptKey.value.trim()) {
    ElMessage.warning('请输入密钥')
    return
  }
  if (!inputText.value.trim()) {
    ElMessage.warning('请输入明文')
    return
  }

  try {
    const { key, config } = getCryptoConfig()
    let result: CryptoJS.lib.CipherParams
    switch (encryptAlgorithm.value) {
      case 'AES':
        result = CryptoJS.AES.encrypt(inputText.value, key, config)
        break
      case 'DES':
        result = CryptoJS.DES.encrypt(inputText.value, key, config)
        break
      case 'TripleDES':
        result = CryptoJS.TripleDES.encrypt(inputText.value, key, config)
        break
      case 'RC4':
        result = CryptoJS.RC4.encrypt(inputText.value, key)
        break
    }
    outputText.value = encryptOutputFormat.value === 'Base64'
      ? result.ciphertext.toString(CryptoJS.enc.Base64)
      : result.ciphertext.toString(CryptoJS.enc.Hex)
    ElMessage.success('加密成功')
  } catch (error) {
    outputText.value = ''
    ElMessage.error(`加密失败：${getErrorMessage(error, '请检查参数')}`)
  }
}

function doSymmetricDecrypt() {
  if (!encryptKey.value.trim()) {
    ElMessage.warning('请输入密钥')
    return
  }
  if (!inputText.value.trim()) {
    ElMessage.warning('请输入密文')
    return
  }

  try {
    const { key, config } = getCryptoConfig()
    const compact = inputText.value.replace(/\s/g, '')
    const ciphertext = /^[0-9a-fA-F]+$/.test(compact)
      ? CryptoJS.enc.Hex.parse(compact)
      : CryptoJS.enc.Base64.parse(compact)
    const cipherParams = CryptoJS.lib.CipherParams.create({ ciphertext })
    let result: CryptoJS.lib.WordArray
    switch (encryptAlgorithm.value) {
      case 'AES':
        result = CryptoJS.AES.decrypt(cipherParams, key, config)
        break
      case 'DES':
        result = CryptoJS.DES.decrypt(cipherParams, key, config)
        break
      case 'TripleDES':
        result = CryptoJS.TripleDES.decrypt(cipherParams, key, config)
        break
      case 'RC4':
        result = CryptoJS.RC4.decrypt(cipherParams, key)
        break
    }
    const decrypted = result.toString(CryptoJS.enc.Utf8)
    if (!decrypted) {
      outputText.value = ''
      ElMessage.error('解密失败：密钥不正确、参数不匹配或密文已损坏')
      return
    }
    outputText.value = decrypted
    ElMessage.success('解密成功')
  } catch (error) {
    outputText.value = ''
    ElMessage.error(`解密失败：${getErrorMessage(error, '请检查参数和密文')}`)
  }
}

function arrayBufferToPem(buffer: ArrayBuffer, label: string): string {
  const bytes = new Uint8Array(buffer)
  let binary = ''
  for (const byte of bytes) {
    binary += String.fromCharCode(byte)
  }
  const lines = btoa(binary).match(/.{1,64}/g) ?? []
  return `-----BEGIN ${label}-----\n${lines.join('\n')}\n-----END ${label}-----`
}

async function generateWithWebCrypto() {
  const keyPair = await window.crypto.subtle.generateKey(
    {
      name: 'RSA-OAEP',
      modulusLength: 2048,
      publicExponent: new Uint8Array([1, 0, 1]),
      hash: 'SHA-256',
    },
    true,
    ['encrypt', 'decrypt'],
  ) as CryptoKeyPair
  const publicBuffer = await window.crypto.subtle.exportKey('spki', keyPair.publicKey)
  const privateBuffer = await window.crypto.subtle.exportKey('pkcs8', keyPair.privateKey)
  rsaPublicKey.value = arrayBufferToPem(publicBuffer, 'PUBLIC KEY')
  rsaPrivateKey.value = arrayBufferToPem(privateBuffer, 'PRIVATE KEY')
}

async function generateWithJsEncrypt() {
  const crypt = new JSEncrypt({ default_key_size: '2048' })
  await new Promise<void>((resolve, reject) => {
    crypt.getKey(() => {
      try {
        rsaPublicKey.value = crypt.getPublicKey()
        rsaPrivateKey.value = crypt.getPrivateKey()
        resolve()
      } catch (error) {
        reject(error)
      }
    })
  })
}

async function generateRsaKeyPair() {
  rsaGenerating.value = true
  try {
    if (window.crypto?.subtle) {
      try {
        await generateWithWebCrypto()
        outputText.value = ''
        ElMessage.success('密钥对生成成功（RSA 2048 位，Web Crypto）')
        return
      } catch {
        // Web Crypto 不可用或被浏览器策略阻止时，降级为纯 JavaScript 生成。
      }
    }
    await generateWithJsEncrypt()
    outputText.value = ''
    ElMessage.success('密钥对生成成功（RSA 2048 位）')
  } catch (error) {
    ElMessage.error(`密钥生成失败：${getErrorMessage(error, '请稍后重试')}`)
  } finally {
    rsaGenerating.value = false
  }
}

function doRsaEncrypt() {
  if (!rsaPublicKey.value.trim()) {
    ElMessage.warning('请填写或生成公钥')
    return
  }
  if (!inputText.value.trim()) {
    ElMessage.warning('请输入明文')
    return
  }

  try {
    const encryptor = new JSEncrypt()
    encryptor.setPublicKey(rsaPublicKey.value.trim())
    const result = encryptor.encrypt(inputText.value)
    if (result === false) {
      outputText.value = ''
      ElMessage.error('加密失败：公钥无效或明文过长（RSA-2048 最多 190 字节）')
      return
    }
    outputText.value = result
    ElMessage.success('公钥加密成功')
  } catch (error) {
    outputText.value = ''
    ElMessage.error(`加密失败：${getErrorMessage(error, '请检查密钥和输入')}`)
  }
}

function doRsaDecrypt() {
  if (!rsaPrivateKey.value.trim()) {
    ElMessage.warning('请填写或生成私钥')
    return
  }
  if (!inputText.value.trim()) {
    ElMessage.warning('请输入密文')
    return
  }

  try {
    const decryptor = new JSEncrypt()
    decryptor.setPrivateKey(rsaPrivateKey.value.trim())
    const result = decryptor.decrypt(inputText.value.trim())
    if (result === false) {
      outputText.value = ''
      ElMessage.error('解密失败：私钥不正确或密文已损坏')
      return
    }
    outputText.value = result
    ElMessage.success('私钥解密成功')
  } catch (error) {
    outputText.value = ''
    ElMessage.error(`解密失败：${getErrorMessage(error, '请检查密钥和密文')}`)
  }
}

function doHash() {
  if (!inputText.value.trim()) {
    ElMessage.warning('请输入文本')
    return
  }
  if (isHmac.value && !hashKey.value.trim()) {
    ElMessage.warning('请输入 HMAC 密钥')
    return
  }

  try {
    let result: CryptoJS.lib.WordArray
    switch (hashAlgorithm.value) {
      case 'MD5':
        result = CryptoJS.MD5(inputText.value)
        break
      case 'SHA1':
        result = CryptoJS.SHA1(inputText.value)
        break
      case 'SHA256':
        result = CryptoJS.SHA256(inputText.value)
        break
      case 'SHA512':
        result = CryptoJS.SHA512(inputText.value)
        break
      case 'HMAC-SHA256':
        result = CryptoJS.HmacSHA256(inputText.value, hashKey.value)
        break
      case 'HMAC-SHA512':
        result = CryptoJS.HmacSHA512(inputText.value, hashKey.value)
        break
    }
    outputText.value = result.toString(CryptoJS.enc.Hex)
    ElMessage.success('计算成功')
  } catch (error) {
    outputText.value = ''
    ElMessage.error(`计算失败：${getErrorMessage(error, '未知错误')}`)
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
  ElMessage.info('已清空输入和结果')
}
</script>

<style scoped>
.encrypt-page {
  padding-bottom: 24px;
}

.encrypt-settings {
  margin-bottom: 16px;
  padding: 18px;
  background: var(--color-card);
  border: 1px solid var(--color-border);
  border-radius: 14px;
  box-shadow: 0 8px 24px rgba(15, 23, 42, 0.04);
}

.settings-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  margin-bottom: 18px;
}

.settings-title {
  margin: 0 0 4px;
  color: var(--color-primary);
  font-size: 16px;
}

.type-switch {
  flex: 0 0 auto;
}

.parameter-grid {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.parameter-grid .tool-field :deep(.el-select) {
  width: 100%;
}

.asymmetric-settings {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.rsa-action-row {
  display: flex;
  align-items: flex-end;
  gap: 14px;
}

.rsa-algorithm-field {
  width: 180px;
}

.rsa-algorithm-field :deep(.el-select) {
  width: 100%;
}

.rsa-generate-field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.rsa-hint {
  flex: 1;
  padding-bottom: 8px;
}

.rsa-key-grid {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.rsa-key-grid :deep(.el-textarea__inner) {
  font-family: Consolas, 'SFMono-Regular', Menlo, monospace;
  font-size: 12px;
  line-height: 1.55;
}

.encrypt-textarea :deep(.el-textarea__inner) {
  min-height: 340px !important;
}

.encrypt-page .tool-output,
.encrypt-page .tool-empty {
  min-height: 340px;
}

@media (max-width: 980px) {
  .parameter-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 720px) {
  .settings-heading,
  .rsa-action-row {
    align-items: stretch;
    flex-direction: column;
  }

  .type-switch {
    display: flex;
    overflow-x: auto;
  }

  .type-switch :deep(.el-radio-button) {
    flex: 1 0 auto;
  }

  .rsa-algorithm-field {
    width: 100%;
  }

  .rsa-hint {
    padding-bottom: 0;
  }
}

@media (max-width: 640px) {
  .encrypt-settings {
    padding: 14px;
  }

  .parameter-grid,
  .rsa-key-grid {
    grid-template-columns: 1fr;
  }
}
</style>
