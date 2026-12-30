<template>
  <div class="tool-page encrypt-page">
    <header class="tool-hero">
      <div>
        <span class="tool-eyebrow">SECURITY TOOLKIT</span>
        <h1 class="tool-title">加密解密</h1>
        <p class="tool-description">
          支持对称加密、非对称加密、混合加密、摘要、密钥派生与数字签名；所有数据仅在当前浏览器内处理。
        </p>
      </div>
      <span class="tool-meta">本地处理 · 数据不上传</span>
    </header>

    <section class="encrypt-settings" aria-label="加密工具设置">
      <div class="settings-heading">
        <div>
          <h2 class="settings-title">选择能力</h2>
          <p class="tool-help">切换类型会清空当前输入和结果，并载入该能力的演示参数。</p>
        </div>
        <el-radio-group v-model="activeType" class="type-switch" @change="handleTypeChange">
          <el-radio-button value="symmetric">对称加密</el-radio-button>
          <el-radio-button value="asymmetric">非对称加密</el-radio-button>
          <el-radio-button value="hybrid">混合加密</el-radio-button>
          <el-radio-button value="hash">哈希摘要</el-radio-button>
          <el-radio-button value="kdf">密钥派生</el-radio-button>
          <el-radio-button value="signature">数字签名</el-radio-button>
        </el-radio-group>
      </div>

      <div
        v-if="formError"
        ref="formErrorElement"
        class="tool-form-alert"
        role="alert"
        tabindex="-1"
        aria-labelledby="operation-error-title"
        aria-describedby="operation-error-message"
      >
        <strong id="operation-error-title">操作未完成</strong>
        <p id="operation-error-message">{{ formError }}</p>
      </div>

      <div v-if="activeType === 'symmetric'" class="tool-form-grid parameter-grid">
        <label class="tool-field">
          <span class="tool-field-label">加密算法</span>
          <el-select v-model="encryptAlgorithm" aria-label="加密算法" @change="handleAlgorithmChange">
            <el-option label="AES" value="AES" />
            <el-option label="ChaCha20-Poly1305" value="ChaCha20Poly1305" />
            <el-option label="XChaCha20-Poly1305" value="XChaCha20Poly1305" />
            <el-option label="AES-GCM-SIV" value="AES-GCM-SIV" />
            <el-option label="SM4" value="SM4" />
            <el-option label="DES" value="DES" />
            <el-option label="3DES" value="TripleDES" />
            <el-option label="RC4" value="RC4" />
          </el-select>
          <span class="tool-help">{{ algorithmDesc }}</span>
        </label>

        <label v-if="availableModes.length > 0" class="tool-field">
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
            :placeholder="encryptKeyPlaceholder"
            @input="clearOutput"
          />
          <span class="tool-help">{{ keyDesc }}</span>
        </label>

        <label class="tool-field">
          <span class="tool-field-label">密钥格式</span>
          <el-select
            v-model="encryptKeyEncoding"
            aria-label="对称加密密钥输入格式"
            @change="clearOutput"
          >
            <el-option label="UTF-8" value="utf8" />
            <el-option label="Hex" value="hex" />
            <el-option label="Base64" value="base64" />
          </el-select>
          <span class="tool-help">Hex 或 Base64 会先解码为原始字节，再用于加解密。</span>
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
          <span class="tool-field-label">密文格式</span>
          <el-select v-model="encryptOutputFormat" aria-label="密文格式" @change="clearOutput">
            <el-option label="Base64" value="Base64" />
            <el-option label="Hex" value="Hex" />
          </el-select>
          <span class="tool-help">{{ outputFormatDesc }}</span>
        </label>
      </div>

      <div
        v-else-if="activeType === 'asymmetric' || activeType === 'hybrid'"
        class="asymmetric-settings"
      >
        <div class="rsa-action-row">
          <label v-if="activeType === 'asymmetric'" class="tool-field rsa-algorithm-field">
            <span class="tool-field-label">加密算法</span>
            <el-select
              v-model="rsaAlgorithm"
              aria-label="非对称加密算法"
              :disabled="rsaGenerating"
              @change="handleAsymmetricAlgorithmChange"
            >
              <el-option label="RSA-OAEP-SHA-256" value="RSA-OAEP" />
              <el-option label="RSA-PKCS#1 v1.5（旧版兼容）" value="RSA-PKCS1-V1_5" />
              <el-option label="SM2" value="SM2" />
            </el-select>
          </label>
          <label v-else class="tool-field rsa-algorithm-field">
            <span class="tool-field-label">加密方案</span>
            <el-select
              v-model="hybridAlgorithm"
              aria-label="混合加密方案"
              :disabled="rsaGenerating"
              @change="handleHybridAlgorithmChange"
            >
              <el-option label="RSA-OAEP + AES-GCM" value="RSA-AES-GCM" />
              <el-option label="X25519 + AES-GCM" value="X25519-AES-GCM" />
            </el-select>
          </label>
          <div class="rsa-generate-field">
            <span class="tool-field-label">密钥对</span>
            <el-button
              :loading="rsaGenerating"
              :disabled="rsaGenerating"
              @click="generateAsymmetricKeyPair"
            >
              <el-icon aria-hidden="true"><Key /></el-icon>
              {{ rsaGenerating ? '正在生成...' : asymmetricKeyButtonText }}
            </el-button>
          </div>
          <p class="tool-help rsa-hint">
            {{ rsaHint }}
          </p>
        </div>

        <div class="tool-form-grid rsa-key-grid">
          <label class="tool-field">
            <span class="tool-field-label">公钥</span>
            <el-input
              v-model="rsaPublicKey"
              type="textarea"
              :rows="4"
              :disabled="rsaGenerating"
              :aria-label="asymmetricPublicKeyAria"
              :placeholder="asymmetricPublicKeyPlaceholder"
              @input="clearOutput"
            />
          </label>
          <label class="tool-field">
            <span class="tool-field-label">私钥</span>
            <el-input
              v-model="rsaPrivateKey"
              type="textarea"
              :rows="4"
              :disabled="rsaGenerating"
              :aria-label="asymmetricPrivateKeyAria"
              :placeholder="asymmetricPrivateKeyPlaceholder"
              @input="clearOutput"
            />
          </label>
        </div>
      </div>

      <div v-else-if="activeType === 'kdf'">
        <KeyDerivationSettings v-model="kdfSettings" :disabled="kdfRunning" />
      </div>

      <div v-else-if="activeType === 'signature'">
        <SignatureSettings
          v-model="signatureSettings"
          :generating="signatureGenerating"
          @generate="generateSignatureKeyPair"
          @algorithm-change="handleSignatureAlgorithmChange"
          @input-change="clearOutput"
        />
      </div>

      <div v-else class="tool-form-grid parameter-grid">
        <label class="tool-field">
          <span class="tool-field-label">摘要算法</span>
          <el-select v-model="hashAlgorithm" aria-label="哈希摘要算法" @change="handleHashAlgorithmChange">
            <el-option label="MD5" value="MD5" />
            <el-option label="SHA-1" value="SHA1" />
            <el-option label="SHA-256" value="SHA256" />
            <el-option label="SHA-384" value="SHA384" />
            <el-option label="SHA-512" value="SHA512" />
            <el-option label="SHA3-256" value="SHA3-256" />
            <el-option label="SHAKE128" value="SHAKE128" />
            <el-option label="SHAKE256" value="SHAKE256" />
            <el-option label="BLAKE3" value="BLAKE3" />
            <el-option label="HMAC-SHA256" value="HMAC-SHA256" />
            <el-option label="HMAC-SHA384" value="HMAC-SHA384" />
            <el-option label="HMAC-SHA512" value="HMAC-SHA512" />
            <el-option label="HMAC-SHA3-256" value="HMAC-SHA3-256" />
            <el-option label="SM3" value="SM3" />
            <el-option label="HMAC-SM3" value="HMAC-SM3" />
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

        <label v-if="isHmac" class="tool-field">
          <span class="tool-field-label">HMAC 密钥格式</span>
          <el-select
            v-model="hashKeyEncoding"
            aria-label="HMAC 密钥输入格式"
            @change="clearOutput"
          >
            <el-option label="UTF-8" value="utf8" />
            <el-option label="Hex" value="hex" />
            <el-option label="Base64" value="base64" />
          </el-select>
          <span class="tool-help">可选择 UTF-8 文本，或直接使用派生得到的 Hex/Base64 密钥。</span>
        </label>

        <label v-if="isShake" class="tool-field">
          <span class="tool-field-label">输出长度</span>
          <el-input-number
            v-model="shakeOutputBytes"
            aria-label="SHAKE 输出字节数"
            :min="1"
            :max="1024"
            :step="1"
            controls-position="right"
            @change="clearOutput"
          />
          <span class="tool-help">单位为字节，默认输出 32 字节（256 位）。</span>
        </label>
      </div>
    </section>

    <section class="tool-workspace" aria-label="加密解密工作区">
      <article class="tool-panel">
        <header class="tool-panel-header">
          <h2 class="tool-panel-title">
            <el-icon aria-hidden="true"><Edit /></el-icon>
            {{ inputTitle }}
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
            :disabled="activeType === 'kdf' && kdfRunning"
            @input="handleInputChange"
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
      <template v-else-if="activeType === 'asymmetric' || activeType === 'hybrid'">
        <el-button type="primary" :disabled="!canRsaEncrypt" @click="doRsaEncrypt">
          <el-icon aria-hidden="true"><Lock /></el-icon>
          公钥加密
        </el-button>
        <el-button type="warning" plain :disabled="!canRsaDecrypt" @click="doRsaDecrypt">
          <el-icon aria-hidden="true"><Unlock /></el-icon>
          私钥解密
        </el-button>
      </template>
      <template v-else-if="activeType === 'signature'">
        <el-button type="primary" :disabled="!canSign" @click="doSign">
          <el-icon aria-hidden="true"><EditPen /></el-icon>
          生成签名
        </el-button>
        <el-button type="warning" plain :disabled="!canVerify" @click="doVerify">
          <el-icon aria-hidden="true"><CircleCheck /></el-icon>
          验证签名
        </el-button>
      </template>
      <el-button
        v-else-if="activeType === 'kdf'"
        type="primary"
        :loading="kdfRunning"
        :disabled="!canKdf || kdfRunning"
        @click="doKdf"
      >
        <el-icon aria-hidden="true"><Key /></el-icon>
        派生密钥
      </el-button>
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
import { computed, nextTick, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import {
  CircleCheck,
  CopyDocument,
  Delete,
  Document,
  Edit,
  EditPen,
  Key,
  Lock,
  MagicStick,
  Unlock,
} from '@element-plus/icons-vue'
import CryptoJS from 'crypto-js'
import JSEncrypt from 'jsencrypt'
import copyToClipboard from '@/utils/clipboard'
import KeyDerivationSettings from '@/components/crypto/KeyDerivationSettings.vue'
import SignatureSettings from '@/components/crypto/SignatureSettings.vue'
import type {
  KdfSettings,
  SignatureSettings as SignatureSettingsState,
} from '@/components/crypto/types'
import {
  decryptAesGcmSiv,
  decryptAesGcm,
  decryptChaCha20Poly1305,
  decryptRsaAesGcmHybrid,
  decryptRsaPkcs1V15,
  decryptRsaOaepSha256,
  decryptX25519AesGcmHybrid,
  decryptXChaCha20Poly1305,
  encryptAesGcm,
  encryptAesGcmSiv,
  encryptChaCha20Poly1305,
  encryptRsaAesGcmHybrid,
  encryptRsaPkcs1V15,
  encryptRsaOaepSha256,
  encryptX25519AesGcmHybrid,
  encryptXChaCha20Poly1305,
  generateX25519KeyPair,
  getLegacyCipherPadding,
} from '@/utils/cipherTool'
import { decodeKeyText } from '@/utils/cryptoBytes'
import type { KeyEncoding } from '@/utils/cryptoBytes'
import { getErrorMessage } from '@/utils/errors'
import { calculateExtendedHash } from '@/utils/hashTool'
import { deriveKey } from '@/utils/keyDerivationTool'
import {
  generateSignatureKeyPair as createSignatureKeyPair,
  signMessage,
  verifySignature,
} from '@/utils/signatureTool'
import {
  decryptSm2,
  decryptSm4Cbc,
  decryptSm4Gcm,
  encryptSm2,
  encryptSm4Cbc,
  encryptSm4Gcm,
  generateSm2KeyPair,
} from '@/utils/smCrypto'

type ActiveType = 'symmetric' | 'asymmetric' | 'hybrid' | 'hash' | 'kdf' | 'signature'
type SymmetricAlgorithm =
  | 'AES'
  | 'ChaCha20Poly1305'
  | 'XChaCha20Poly1305'
  | 'AES-GCM-SIV'
  | 'SM4'
  | 'DES'
  | 'TripleDES'
  | 'RC4'
type CipherMode = 'GCM' | 'CBC' | 'ECB' | 'CTR' | 'CFB'
type LegacyCipherMode = Exclude<CipherMode, 'GCM'>
type AsymmetricAlgorithm = 'RSA-OAEP' | 'RSA-PKCS1-V1_5' | 'SM2'
type HybridAlgorithm = 'RSA-AES-GCM' | 'X25519-AES-GCM'
type AsymmetricKeyKind = 'RSA' | 'SM2' | 'X25519'
type OutputFormat = 'Base64' | 'Hex'
type HashAlgorithm =
  | 'MD5'
  | 'SHA1'
  | 'SHA256'
  | 'SHA384'
  | 'SHA512'
  | 'SHA3-256'
  | 'SHAKE128'
  | 'SHAKE256'
  | 'BLAKE3'
  | 'HMAC-SHA256'
  | 'HMAC-SHA384'
  | 'HMAC-SHA512'
  | 'HMAC-SHA3-256'
  | 'SM3'
  | 'HMAC-SM3'

interface CryptoConfig {
  key: CryptoJS.lib.WordArray
  config: {
    mode: typeof CryptoJS.mode.CBC
    padding: ReturnType<typeof getLegacyCipherPadding>
    iv?: CryptoJS.lib.WordArray
  }
}

interface SymmetricExample {
  key: string
  iv: string
}

const activeType = ref<ActiveType>('symmetric')
const inputText = ref('')
const outputText = ref('')
const formError = ref('')
const formErrorElement = ref<HTMLElement | null>(null)

// 源码内置演示参数，用于快速体验，页面中可自由修改。
const SYMMETRIC_EXAMPLES: Record<SymmetricAlgorithm, SymmetricExample> = {
  AES: { key: 'ihaierForTodoKey', iv: 'ihaierForTodo_Iv' },
  ChaCha20Poly1305: { key: 'StackChaCha20DemoKey32Bytes!2026', iv: '' },
  XChaCha20Poly1305: { key: 'StackXChaCha20DemoKey32Byte!2026', iv: '' },
  'AES-GCM-SIV': { key: 'StackAesGcmSivDemoKey32Byte!2026', iv: '' },
  SM4: { key: 'StackSM4DemoKey!', iv: 'StackSM4DemoIV16' },
  DES: { key: 'DesKey01', iv: 'DesIv_01' },
  TripleDES: { key: '3DesKey24Bytes!TestKey!!', iv: 'DesIv_01' },
  RC4: { key: 'RC4StreamKey!@#8', iv: '' },
}
const HMAC_EXAMPLE_KEY = 'stack-demo-hmac-key'

const encryptKey = ref(SYMMETRIC_EXAMPLES.AES.key)
const encryptKeyEncoding = ref<KeyEncoding>('utf8')
const encryptIV = ref(SYMMETRIC_EXAMPLES.AES.iv)
const encryptAlgorithm = ref<SymmetricAlgorithm>('AES')
const encryptMode = ref<CipherMode>('CBC')
const encryptOutputFormat = ref<OutputFormat>('Base64')

const rsaAlgorithm = ref<AsymmetricAlgorithm>('RSA-OAEP')
const hybridAlgorithm = ref<HybridAlgorithm>('RSA-AES-GCM')
const rsaPublicKey = ref('')
const rsaPrivateKey = ref('')
const rsaGenerating = ref(false)
const asymmetricKeyKind = ref<AsymmetricKeyKind>('RSA')

const hashAlgorithm = ref<HashAlgorithm>('SHA256')
const hashKey = ref(HMAC_EXAMPLE_KEY)
const hashKeyEncoding = ref<KeyEncoding>('utf8')
const shakeOutputBytes = ref(32)

const kdfSettings = ref<KdfSettings>({
  algorithm: 'PBKDF2-HMAC-SHA256',
  salt: 'stack-demo-salt-2026',
  outputBytes: 32,
  iterations: 600_000,
  memoryKiB: 65_536,
  parallelism: 1,
  timeCost: 3,
  encoding: 'Hex',
})
const kdfRunning = ref(false)

const signatureSettings = ref<SignatureSettingsState>({
  algorithm: 'RSA-PSS-SHA-256',
  publicKey: '',
  privateKey: '',
  signatureInput: '',
})
const signatureGenerating = ref(false)
let asymmetricRequestId = 0
let signatureRequestId = 0
let kdfRequestId = 0

const algorithmDescriptions: Record<SymmetricAlgorithm, string> = {
  AES: '常用对称加密标准，安全性与性能均衡。',
  ChaCha20Poly1305: '现代认证加密算法，使用 256 位密钥并自动生成随机 Nonce。',
  XChaCha20Poly1305: '扩展 Nonce 的 ChaCha20-Poly1305，使用 24 字节随机 Nonce，适合大范围随机数场景。',
  'AES-GCM-SIV': '非易失性内存友好的 AES 认证加密模式，使用随机 12 字节 Nonce 与认证标签。',
  SM4: '国密分组密码，支持认证加密 GCM 与兼容模式 CBC。',
  DES: '老旧标准，56 位密钥已不安全，仅用于兼容旧系统。',
  TripleDES: 'DES 的增强版本，通过三次处理提高兼容场景下的安全性。',
  RC4: '流加密算法，速度快但安全性已不足，仅用于兼容旧系统。',
}

const modeDescriptions: Record<CipherMode, string> = {
  GCM: '认证加密模式，提供机密性和防篡改校验；随机 IV 与认证标签会自动包含在密文中。',
  CBC: '密文分组链接模式，前后分组相关，需要 IV。',
  ECB: '电子密码本模式，相同明文会产生相同密文，不建议用于新系统。',
  CTR: '计数器模式，可并行计算，需要 Nonce 与计数器初始值。',
  CFB: '密文反馈模式，适合流式加密，需要 IV。',
}

const hashDescriptions: Record<HashAlgorithm, string> = {
  MD5: '128 位哈希，已不安全，仅适合非安全场景的完整性校验。',
  SHA1: '160 位哈希，已被淘汰，不建议用于安全用途。',
  SHA256: '256 位哈希，常用的安全摘要算法。',
  SHA384: '384 位 SHA-2 摘要，常用于 TLS 与标准数据交换。',
  SHA512: '512 位哈希，安全强度更高。',
  'SHA3-256': 'FIPS 202 定义的 SHA-3 标准摘要，输出 256 位结果。',
  SHAKE128: '可扩展输出函数，可按字节数生成任意长度结果。',
  SHAKE256: '更高安全强度的可扩展输出函数，可按字节数生成任意长度结果。',
  BLAKE3: '高速现代摘要算法，适合文本与文件的完整性校验。',
  'HMAC-SHA256': '带密钥的 SHA-256，用于消息认证与完整性校验。',
  'HMAC-SHA384': '带密钥的 SHA-384，用于消息认证与完整性校验。',
  'HMAC-SHA512': '带密钥的 SHA-512，用于消息认证与完整性校验。',
  'HMAC-SHA3-256': '基于 SHA3-256 的消息认证码，用于校验完整性与来源。',
  SM3: '国密 256 位摘要算法，输出 64 位十六进制结果。',
  'HMAC-SM3': '基于国密 SM3 的消息认证码，用于校验完整性与来源。',
}

const availableModes = computed<CipherMode[]>(() => {
  if (encryptAlgorithm.value === 'AES') return ['GCM', 'CBC', 'ECB', 'CTR', 'CFB']
  if (encryptAlgorithm.value === 'SM4') return ['GCM', 'CBC']
  if (
    encryptAlgorithm.value === 'ChaCha20Poly1305'
    || encryptAlgorithm.value === 'XChaCha20Poly1305'
    || encryptAlgorithm.value === 'AES-GCM-SIV'
    || encryptAlgorithm.value === 'RC4'
  ) return []
  return ['CBC', 'ECB']
})
const showIV = computed(() =>
  encryptAlgorithm.value !== 'RC4'
  && encryptAlgorithm.value !== 'ChaCha20Poly1305'
  && encryptAlgorithm.value !== 'XChaCha20Poly1305'
  && encryptAlgorithm.value !== 'AES-GCM-SIV'
  && encryptMode.value !== 'ECB'
  && encryptMode.value !== 'GCM',
)
const ivPlaceholder = computed(() => {
  const bytes = encryptAlgorithm.value === 'AES' || encryptAlgorithm.value === 'SM4' ? 16 : 8
  return encryptMode.value === 'CTR'
    ? `Nonce 计数器初始值（${bytes} 字节）`
    : `初始向量（${bytes} 字节）`
})
const ivDesc = computed(() =>
  encryptMode.value === 'CTR'
    ? '计数器初始值，解密时需使用相同 Nonce。'
    : '初始向量，解密时需使用相同 IV；建议每次加密更换。',
)
const algorithmDesc = computed(() => algorithmDescriptions[encryptAlgorithm.value])
const modeDesc = computed(() => modeDescriptions[encryptMode.value])
const keyDesc = computed(() => {
  const format = encryptKeyEncoding.value === 'utf8'
    ? 'UTF-8 文本'
    : encryptKeyEncoding.value === 'hex' ? 'Hex' : 'Base64'
  if (encryptAlgorithm.value === 'ChaCha20Poly1305') {
    return `密钥按 ${format} 解析后必须为 32 字节；每次加密都会生成新的随机 Nonce。`
  }
  if (encryptAlgorithm.value === 'XChaCha20Poly1305') {
    return `密钥按 ${format} 解析后必须为 32 字节；每次加密都会生成新的 24 字节随机 Nonce。`
  }
  if (encryptAlgorithm.value === 'AES-GCM-SIV') {
    return `密钥按 ${format} 解析后必须为 16、24 或 32 字节；每次加密都会生成新的随机 Nonce。`
  }
  if (encryptAlgorithm.value === 'SM4') {
    return `密钥按 ${format} 解析后必须为 16 字节；GCM 会自动生成随机 IV。`
  }
  return encryptMode.value === 'GCM'
    ? `密钥按 ${format} 解析后必须为 16、24 或 32 字节；每次加密都会生成新的随机 IV。`
    : `密钥按 ${format} 解析后直接作为原始字节使用，请确保加解密双方参数完全一致。`
})
const encryptKeyPlaceholder = computed(() => {
  if (encryptAlgorithm.value === 'ChaCha20Poly1305') return '请输入 32 字节密钥'
  if (encryptAlgorithm.value === 'XChaCha20Poly1305') return '请输入 32 字节密钥'
  if (encryptAlgorithm.value === 'AES-GCM-SIV') return '请输入 16、24 或 32 字节密钥'
  if (encryptAlgorithm.value === 'SM4') return '请输入 16 字节密钥'
  return '加解密使用同一密钥'
})
const outputFormatDesc = computed(() => {
  if (encryptAlgorithm.value === 'ChaCha20Poly1305') {
    return '密文包含随机 Nonce 和 16 字节认证标签；解密时按所选格式读取。'
  }
  if (encryptAlgorithm.value === 'XChaCha20Poly1305') {
    return '密文包含随机 24 字节 Nonce 和 16 字节认证标签；解密时按所选格式读取。'
  }
  if (encryptAlgorithm.value === 'AES-GCM-SIV') {
    return '密文包含随机 12 字节 Nonce 和 16 字节认证标签；解密时按所选格式读取。'
  }
  if (encryptAlgorithm.value === 'SM4') {
    return encryptMode.value === 'GCM'
      ? 'SM4-GCM 密文包含随机 IV 和 16 字节认证标签；解密时按所选格式读取。'
      : 'SM4-CBC 只输出密文，IV 由上方参数单独提供；解密时按所选格式读取。'
  }
  return encryptMode.value === 'GCM'
    ? 'AES-GCM 密文包含随机 IV 和 16 字节认证标签；解密时按所选格式读取。'
    : '传统模式只输出密文，不包含 OpenSSL Salted__ 包装；解密时按所选格式读取。'
})
const rsaHint = computed(() => {
  if (activeType.value === 'hybrid') {
    return hybridAlgorithm.value === 'X25519-AES-GCM'
      ? '使用接收方 X25519 公钥与临时密钥对协商共享密钥，再由 AES-256-GCM 加密任意长度内容。'
      : '使用 RSA-OAEP 包裹随机 AES-256 密钥，再由 AES-GCM 加密任意长度内容。'
  }
  switch (rsaAlgorithm.value) {
    case 'RSA-OAEP':
      return '使用 OAEP-SHA-256；可加密长度取决于 RSA 密钥位数，RSA-2048 单次最多 190 字节。'
    case 'RSA-PKCS1-V1_5':
      return '旧系统兼容模式，使用 RSAES-PKCS1-v1_5；RSA-2048 单次最多 245 字节。'
    case 'SM2':
      return '国密 SM2 非对称加密，密文格式为 C1C3C2 Hex，公钥和私钥均为 Hex。'
  }
})
const isSm2Selected = computed(() =>
  activeType.value === 'asymmetric' && rsaAlgorithm.value === 'SM2',
)
const isX25519HybridSelected = computed(() =>
  activeType.value === 'hybrid' && hybridAlgorithm.value === 'X25519-AES-GCM',
)
const asymmetricKeyButtonText = computed(() =>
  isX25519HybridSelected.value
    ? '生成 X25519 密钥对'
    : isSm2Selected.value ? '生成 SM2 密钥对' : '生成 RSA 密钥对（2048 位）',
)
const asymmetricPublicKeyAria = computed(() =>
  isX25519HybridSelected.value ? 'X25519 公钥' : isSm2Selected.value ? 'SM2 公钥' : 'RSA 公钥',
)
const asymmetricPrivateKeyAria = computed(() =>
  isX25519HybridSelected.value ? 'X25519 私钥' : isSm2Selected.value ? 'SM2 私钥' : 'RSA 私钥',
)
const asymmetricPublicKeyPlaceholder = computed(() => {
  if (isX25519HybridSelected.value) return '粘贴 64 位 X25519 公钥 Hex，或点击上方按钮生成'
  return isSm2Selected.value
    ? '粘贴 130 位 SM2 Hex 公钥，或点击上方按钮生成'
    : '粘贴 PEM 公钥，或点击上方按钮生成\n-----BEGIN PUBLIC KEY-----'
})
const asymmetricPrivateKeyPlaceholder = computed(() => {
  if (isX25519HybridSelected.value) return '粘贴 64 位 X25519 私钥 Hex，或点击上方按钮生成'
  return isSm2Selected.value
    ? '粘贴 64 位 SM2 Hex 私钥，或点击上方按钮生成'
    : '粘贴 PEM 私钥，或点击上方按钮生成\n-----BEGIN PRIVATE KEY-----'
})
const isHmac = computed(() => hashAlgorithm.value.startsWith('HMAC-'))
const isShake = computed(() => hashAlgorithm.value === 'SHAKE128' || hashAlgorithm.value === 'SHAKE256')
const hashDesc = computed(() => hashDescriptions[hashAlgorithm.value])
const outputTitle = computed(() => {
  if (activeType.value === 'hash') return `${hashAlgorithm.value} 结果`
  if (activeType.value === 'kdf') return '派生密钥'
  if (activeType.value === 'signature') return '签名结果'
  return '结果'
})
const inputTitle = computed(() => {
  if (activeType.value === 'kdf') return '口令'
  if (activeType.value === 'signature') return '消息'
  return '输入'
})
const inputPlaceholder = computed(() => {
  if (activeType.value === 'symmetric') return '输入待加密的明文，或待解密的 Hex / Base64 密文...'
  if (activeType.value === 'hybrid') {
    return `输入待加密的任意长度文本，或待解密的 ${hybridAlgorithm.value.replace('-AES-GCM', ' + AES-GCM')} 混合密文...`
  }
  if (activeType.value === 'asymmetric') {
    if (rsaAlgorithm.value === 'SM2') return '输入待加密的明文，或待解密的 SM2 Hex 密文...'
    return '输入待加密的明文（长度受 RSA 密钥位数限制），或待解密的 Base64 密文...'
  }
  if (activeType.value === 'kdf') return '输入用于派生密钥的口令...'
  if (activeType.value === 'signature') return '输入待签名或待验证的消息文本...'
  return '输入待计算摘要的文本内容...'
})

const canSymmetric = computed(() =>
  Boolean(encryptKey.value && inputText.value)
  && (!showIV.value || Boolean(encryptIV.value)),
)
const canRsaEncrypt = computed(() => Boolean(rsaPublicKey.value.trim() && inputText.value))
const canRsaDecrypt = computed(() => Boolean(rsaPrivateKey.value.trim() && inputText.value))
const canHash = computed(() =>
  Boolean(inputText.value) && (!isHmac.value || Boolean(hashKey.value)),
)
const canKdf = computed(() =>
  Boolean(inputText.value) && Boolean(kdfSettings.value.salt),
)
const canSign = computed(() =>
  Boolean(inputText.value && signatureSettings.value.privateKey.trim()),
)
const canVerify = computed(() =>
  Boolean(
    inputText.value
    && signatureSettings.value.publicKey.trim()
    && signatureSettings.value.signatureInput.trim(),
  ),
)

watch(kdfSettings, () => {
  kdfRequestId += 1
  kdfRunning.value = false
  clearOutput()
}, { deep: true })
watch(
  () => [
    signatureSettings.value.algorithm,
    signatureSettings.value.publicKey,
    signatureSettings.value.privateKey,
  ],
  clearOutput,
)

function clearOutput() {
  outputText.value = ''
  formError.value = ''
}

function reportWarning(message: string) {
  formError.value = message
  ElMessage.warning(message)
  void nextTick(() => formErrorElement.value?.focus())
}

function reportError(message: string) {
  formError.value = message
  ElMessage.error(message)
  void nextTick(() => formErrorElement.value?.focus())
}

function handleInputChange() {
  kdfRequestId += 1
  kdfRunning.value = false
  clearOutput()
}

function invalidateAsymmetricGeneration() {
  asymmetricRequestId += 1
  rsaGenerating.value = false
}

function invalidateSignatureGeneration() {
  signatureRequestId += 1
  signatureGenerating.value = false
}

function handleTypeChange(nextType: ActiveType) {
  invalidateAsymmetricGeneration()
  invalidateSignatureGeneration()
  kdfRequestId += 1
  kdfRunning.value = false
  const nextKeyKind: AsymmetricKeyKind | null = nextType === 'hybrid'
    ? (hybridAlgorithm.value === 'X25519-AES-GCM' ? 'X25519' : 'RSA')
    : nextType === 'asymmetric'
      ? (rsaAlgorithm.value === 'SM2' ? 'SM2' : 'RSA')
      : null
  if (nextKeyKind && asymmetricKeyKind.value !== nextKeyKind) {
    rsaPublicKey.value = ''
    rsaPrivateKey.value = ''
    asymmetricKeyKind.value = nextKeyKind
  }
  if (nextType === 'kdf') {
    inputText.value = 'stack-demo-password'
  } else if (nextType === 'signature') {
    inputText.value = '斯塔克工具签名示例'
  } else {
    inputText.value = ''
  }
  outputText.value = ''
}

function handleAlgorithmChange() {
  const example = SYMMETRIC_EXAMPLES[encryptAlgorithm.value]
  encryptKey.value = example.key
  encryptKeyEncoding.value = 'utf8'
  encryptIV.value = example.iv
  encryptMode.value = encryptAlgorithm.value === 'SM4' ? 'GCM' : 'CBC'
  outputText.value = ''
}

function handleAsymmetricAlgorithmChange() {
  invalidateAsymmetricGeneration()
  asymmetricKeyKind.value = rsaAlgorithm.value === 'SM2' ? 'SM2' : 'RSA'
  rsaPublicKey.value = ''
  rsaPrivateKey.value = ''
  outputText.value = ''
}

function handleHybridAlgorithmChange() {
  invalidateAsymmetricGeneration()
  asymmetricKeyKind.value = hybridAlgorithm.value === 'X25519-AES-GCM' ? 'X25519' : 'RSA'
  rsaPublicKey.value = ''
  rsaPrivateKey.value = ''
  outputText.value = ''
}

function handleSignatureAlgorithmChange() {
  invalidateSignatureGeneration()
  signatureSettings.value.publicKey = ''
  signatureSettings.value.privateKey = ''
  signatureSettings.value.signatureInput = ''
  outputText.value = ''
}

function handleHashAlgorithmChange() {
  if (isHmac.value && !hashKey.value) {
    hashKey.value = HMAC_EXAMPLE_KEY
    hashKeyEncoding.value = 'utf8'
  }
  outputText.value = ''
}

function getCryptoConfig(): CryptoConfig {
  if (encryptMode.value === 'GCM') {
    throw new Error('AES-GCM 不使用 CryptoJS 传统配置')
  }
  const modeMap: Record<LegacyCipherMode, typeof CryptoJS.mode.CBC> = {
    CBC: CryptoJS.mode.CBC,
    ECB: CryptoJS.mode.ECB,
    CTR: CryptoJS.mode.CTR,
    CFB: CryptoJS.mode.CFB,
  }
  const keyBytes = decodeKeyText(encryptKey.value, encryptKeyEncoding.value)
  if (encryptAlgorithm.value === 'AES' && ![16, 24, 32].includes(keyBytes.length)) {
    throw new Error('AES 密钥必须为 16、24 或 32 字节')
  }
  if (encryptAlgorithm.value === 'DES' && keyBytes.length !== 8) {
    throw new Error('DES 密钥必须为 8 字节')
  }
  if (
    encryptAlgorithm.value === 'TripleDES'
    && ![16, 24].includes(keyBytes.length)
  ) {
    throw new Error('3DES 密钥必须为 16 或 24 字节')
  }
  const key = CryptoJS.lib.WordArray.create(keyBytes)
  const config: CryptoConfig['config'] = {
    mode: modeMap[encryptMode.value],
    padding: getLegacyCipherPadding(encryptMode.value),
  }
  if (showIV.value && encryptIV.value.length > 0) {
    config.iv = CryptoJS.enc.Utf8.parse(encryptIV.value)
  }
  return { key, config }
}

function doSymmetricEncrypt() {
  formError.value = ''
  if (!encryptKey.value) {
    reportWarning('请输入密钥')
    return
  }
  if (!inputText.value) {
    reportWarning('请输入明文')
    return
  }

  try {
    const encoding = encryptOutputFormat.value === 'Base64' ? 'base64' : 'hex'
    const keyBytes = decodeKeyText(encryptKey.value, encryptKeyEncoding.value)
    if (encryptAlgorithm.value === 'ChaCha20Poly1305') {
      outputText.value = encryptChaCha20Poly1305(inputText.value, keyBytes, encoding)
      ElMessage.success('ChaCha20-Poly1305 加密成功')
      return
    }
    if (encryptAlgorithm.value === 'XChaCha20Poly1305') {
      outputText.value = encryptXChaCha20Poly1305(inputText.value, keyBytes, encoding)
      ElMessage.success('XChaCha20-Poly1305 加密成功')
      return
    }
    if (encryptAlgorithm.value === 'AES-GCM-SIV') {
      outputText.value = encryptAesGcmSiv(inputText.value, keyBytes, encoding)
      ElMessage.success('AES-GCM-SIV 加密成功')
      return
    }
    if (encryptAlgorithm.value === 'SM4') {
      outputText.value = encryptMode.value === 'GCM'
        ? encryptSm4Gcm(inputText.value, keyBytes, encoding)
        : encryptSm4Cbc(inputText.value, keyBytes, encryptIV.value, encoding)
      ElMessage.success(`SM4-${encryptMode.value} 加密成功`)
      return
    }
    if (encryptAlgorithm.value === 'AES' && encryptMode.value === 'GCM') {
      outputText.value = encryptAesGcm(inputText.value, keyBytes, encoding)
      ElMessage.success('AES-GCM 加密成功')
      return
    }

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
    reportError(`加密失败：${getErrorMessage(error, '请检查参数')}`)
  }
}

function doSymmetricDecrypt() {
  formError.value = ''
  if (!encryptKey.value) {
    reportWarning('请输入密钥')
    return
  }
  if (!inputText.value) {
    reportWarning('请输入密文')
    return
  }

  try {
    const encoding = encryptOutputFormat.value === 'Base64' ? 'base64' : 'hex'
    const keyBytes = decodeKeyText(encryptKey.value, encryptKeyEncoding.value)
    if (encryptAlgorithm.value === 'ChaCha20Poly1305') {
      outputText.value = decryptChaCha20Poly1305(inputText.value, keyBytes, encoding)
      ElMessage.success('ChaCha20-Poly1305 解密成功')
      return
    }
    if (encryptAlgorithm.value === 'XChaCha20Poly1305') {
      outputText.value = decryptXChaCha20Poly1305(inputText.value, keyBytes, encoding)
      ElMessage.success('XChaCha20-Poly1305 解密成功')
      return
    }
    if (encryptAlgorithm.value === 'AES-GCM-SIV') {
      outputText.value = decryptAesGcmSiv(inputText.value, keyBytes, encoding)
      ElMessage.success('AES-GCM-SIV 解密成功')
      return
    }
    if (encryptAlgorithm.value === 'SM4') {
      outputText.value = encryptMode.value === 'GCM'
        ? decryptSm4Gcm(inputText.value, keyBytes, encoding)
        : decryptSm4Cbc(inputText.value, keyBytes, encryptIV.value, encoding)
      ElMessage.success(`SM4-${encryptMode.value} 解密成功`)
      return
    }
    if (encryptAlgorithm.value === 'AES' && encryptMode.value === 'GCM') {
      outputText.value = decryptAesGcm(inputText.value, keyBytes, encoding)
      ElMessage.success('AES-GCM 解密成功')
      return
    }

    const { key, config } = getCryptoConfig()
    const compact = inputText.value.replace(/\s/g, '')
    const ciphertext = encryptOutputFormat.value === 'Hex'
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
      reportError('解密失败：密钥不正确、参数不匹配或密文已损坏')
      return
    }
    outputText.value = decrypted
    ElMessage.success('解密成功')
  } catch (error) {
    outputText.value = ''
    reportError(`解密失败：${getErrorMessage(error, '请检查参数和密文')}`)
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

async function generateWithWebCrypto(): Promise<{ publicKey: string; privateKey: string }> {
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
  return {
    publicKey: arrayBufferToPem(publicBuffer, 'PUBLIC KEY'),
    privateKey: arrayBufferToPem(privateBuffer, 'PRIVATE KEY'),
  }
}

async function generateWithJsEncrypt(): Promise<{ publicKey: string; privateKey: string }> {
  const crypt = new JSEncrypt({ default_key_size: '2048' })
  return new Promise((resolve, reject) => {
    crypt.getKey(() => {
      try {
        resolve({
          publicKey: crypt.getPublicKey(),
          privateKey: crypt.getPrivateKey(),
        })
      } catch (error) {
        reject(error)
      }
    })
  })
}

async function generateAsymmetricKeyPair() {
  formError.value = ''
  const requestId = ++asymmetricRequestId
  const targetKeyKind: AsymmetricKeyKind = isX25519HybridSelected.value
    ? 'X25519'
    : isSm2Selected.value ? 'SM2' : 'RSA'
  rsaGenerating.value = true
  try {
    if (targetKeyKind === 'X25519') {
      const keyPair = generateX25519KeyPair()
      if (requestId !== asymmetricRequestId) return
      asymmetricKeyKind.value = targetKeyKind
      rsaPublicKey.value = keyPair.publicKey
      rsaPrivateKey.value = keyPair.privateKey
      outputText.value = ''
      ElMessage.success('X25519 密钥对生成成功')
      return
    }

    if (targetKeyKind === 'SM2') {
      const keyPair = generateSm2KeyPair()
      if (requestId !== asymmetricRequestId) return
      asymmetricKeyKind.value = targetKeyKind
      rsaPublicKey.value = keyPair.publicKey
      rsaPrivateKey.value = keyPair.privateKey
      outputText.value = ''
      ElMessage.success('SM2 密钥对生成成功')
      return
    }

    if (window.crypto?.subtle) {
      try {
        const keyPair = await generateWithWebCrypto()
        if (requestId !== asymmetricRequestId) return
        asymmetricKeyKind.value = targetKeyKind
        rsaPublicKey.value = keyPair.publicKey
        rsaPrivateKey.value = keyPair.privateKey
        outputText.value = ''
        ElMessage.success('密钥对生成成功（RSA 2048 位，Web Crypto）')
        return
      } catch {
        // Web Crypto 不可用或被浏览器策略阻止时，降级为纯 JavaScript 生成。
      }
    }
    const keyPair = await generateWithJsEncrypt()
    if (requestId !== asymmetricRequestId) return
    asymmetricKeyKind.value = targetKeyKind
    rsaPublicKey.value = keyPair.publicKey
    rsaPrivateKey.value = keyPair.privateKey
    outputText.value = ''
    ElMessage.success('密钥对生成成功（RSA 2048 位）')
  } catch (error) {
    if (requestId !== asymmetricRequestId) return
    reportError(`密钥生成失败：${getErrorMessage(error, '请稍后重试')}`)
  } finally {
    if (requestId === asymmetricRequestId) {
      rsaGenerating.value = false
    }
  }
}

function doRsaEncrypt() {
  formError.value = ''
  if (!rsaPublicKey.value.trim()) {
    reportWarning('请填写或生成公钥')
    return
  }
  if (!inputText.value) {
    reportWarning('请输入明文')
    return
  }

  try {
    if (activeType.value === 'hybrid') {
      if (hybridAlgorithm.value === 'X25519-AES-GCM') {
        outputText.value = encryptX25519AesGcmHybrid(rsaPublicKey.value, inputText.value)
        ElMessage.success('X25519 + AES-GCM 混合加密成功')
      } else {
        outputText.value = encryptRsaAesGcmHybrid(rsaPublicKey.value, inputText.value)
        ElMessage.success('RSA-OAEP + AES-GCM 混合加密成功')
      }
      return
    }

    switch (rsaAlgorithm.value) {
      case 'RSA-OAEP':
        outputText.value = encryptRsaOaepSha256(rsaPublicKey.value, inputText.value)
        ElMessage.success('RSA-OAEP-SHA-256 加密成功')
        break
      case 'RSA-PKCS1-V1_5':
        outputText.value = encryptRsaPkcs1V15(rsaPublicKey.value, inputText.value)
        ElMessage.success('RSA-PKCS#1 v1.5 加密成功')
        break
      case 'SM2':
        outputText.value = encryptSm2(inputText.value, rsaPublicKey.value)
        ElMessage.success('SM2 加密成功')
        break
    }
  } catch (error) {
    outputText.value = ''
    reportError(`加密失败：${getErrorMessage(error, '请检查密钥和输入')}`)
  }
}

function doRsaDecrypt() {
  formError.value = ''
  if (!rsaPrivateKey.value.trim()) {
    reportWarning('请填写或生成私钥')
    return
  }
  if (!inputText.value) {
    reportWarning('请输入密文')
    return
  }

  try {
    if (activeType.value === 'hybrid') {
      if (hybridAlgorithm.value === 'X25519-AES-GCM') {
        outputText.value = decryptX25519AesGcmHybrid(rsaPrivateKey.value, inputText.value)
        ElMessage.success('X25519 + AES-GCM 混合解密成功')
      } else {
        outputText.value = decryptRsaAesGcmHybrid(rsaPrivateKey.value, inputText.value)
        ElMessage.success('RSA-OAEP + AES-GCM 混合解密成功')
      }
      return
    }

    switch (rsaAlgorithm.value) {
      case 'RSA-OAEP':
        outputText.value = decryptRsaOaepSha256(rsaPrivateKey.value, inputText.value)
        ElMessage.success('RSA-OAEP-SHA-256 解密成功')
        break
      case 'RSA-PKCS1-V1_5':
        outputText.value = decryptRsaPkcs1V15(rsaPrivateKey.value, inputText.value)
        ElMessage.success('RSA-PKCS#1 v1.5 解密成功')
        break
      case 'SM2':
        outputText.value = decryptSm2(inputText.value, rsaPrivateKey.value)
        ElMessage.success('SM2 解密成功')
        break
    }
  } catch (error) {
    outputText.value = ''
    reportError(`解密失败：${getErrorMessage(error, '请检查密钥和密文')}`)
  }
}

function doHash() {
  formError.value = ''
  if (!inputText.value) {
    reportWarning('请输入文本')
    return
  }
  if (isHmac.value && !hashKey.value) {
    reportWarning('请输入 HMAC 密钥')
    return
  }

  try {
    const currentAlgorithm = hashAlgorithm.value
    const hashKeyBytes = isHmac.value
      ? decodeKeyText(hashKey.value, hashKeyEncoding.value)
      : new Uint8Array()
    switch (currentAlgorithm) {
      case 'SHA384':
      case 'HMAC-SHA384':
      case 'SHA3-256':
      case 'SHAKE128':
      case 'SHAKE256':
      case 'HMAC-SHA3-256':
      case 'BLAKE3':
      case 'SM3':
      case 'HMAC-SM3':
        outputText.value = calculateExtendedHash(
          currentAlgorithm,
          inputText.value,
          hashKeyBytes,
          shakeOutputBytes.value,
        )
        ElMessage.success('计算成功')
        return
    }

    let result: CryptoJS.lib.WordArray
    switch (currentAlgorithm) {
      case 'MD5':
        result = CryptoJS.MD5(inputText.value)
        break
      case 'SHA1':
        result = CryptoJS.SHA1(inputText.value)
        break
      case 'SHA256':
        result = CryptoJS.SHA256(inputText.value)
        break
      case 'HMAC-SHA256':
        result = CryptoJS.HmacSHA256(
          inputText.value,
          CryptoJS.lib.WordArray.create(hashKeyBytes),
        )
        break
      case 'SHA512':
        result = CryptoJS.SHA512(inputText.value)
        break
      case 'HMAC-SHA512':
        result = CryptoJS.HmacSHA512(
          inputText.value,
          CryptoJS.lib.WordArray.create(hashKeyBytes),
        )
        break
    }
    outputText.value = result.toString(CryptoJS.enc.Hex)
    ElMessage.success('计算成功')
  } catch (error) {
    outputText.value = ''
    reportError(`计算失败：${getErrorMessage(error, '未知错误')}`)
  }
}

async function doKdf() {
  formError.value = ''
  if (!inputText.value) {
    reportWarning('请输入口令')
    return
  }
  if (!kdfSettings.value.salt) {
    reportWarning('请输入盐值')
    return
  }

  const requestId = ++kdfRequestId
  const password = inputText.value
  const current = { ...kdfSettings.value }
  kdfRunning.value = true
  try {
    const result = await deriveKey(
      current.algorithm,
      password,
      current.salt,
      current.outputBytes,
      {
        iterations: current.iterations,
        memoryKiB: current.memoryKiB,
        parallelism: current.parallelism,
        timeCost: current.timeCost,
      },
      current.encoding === 'Base64' ? 'base64' : 'hex',
    )
    if (requestId !== kdfRequestId) return
    outputText.value = result
    ElMessage.success(`${current.algorithm} 密钥派生成功`)
  } catch (error) {
    if (requestId !== kdfRequestId) return
    outputText.value = ''
    reportError(`密钥派生失败：${getErrorMessage(error, '请检查参数')}`)
  } finally {
    if (requestId === kdfRequestId) {
      kdfRunning.value = false
    }
  }
}

async function generateSignatureKeyPair() {
  formError.value = ''
  const requestId = ++signatureRequestId
  const algorithm = signatureSettings.value.algorithm
  signatureGenerating.value = true
  try {
    const keyPair = await createSignatureKeyPair(algorithm)
    if (requestId !== signatureRequestId) return
    signatureSettings.value.publicKey = keyPair.publicKey
    signatureSettings.value.privateKey = keyPair.privateKey
    signatureSettings.value.signatureInput = ''
    outputText.value = ''
    ElMessage.success(`${algorithm} 密钥对生成成功`)
  } catch (error) {
    if (requestId !== signatureRequestId) return
    reportError(`密钥生成失败：${getErrorMessage(error, '请稍后重试')}`)
  } finally {
    if (requestId === signatureRequestId) {
      signatureGenerating.value = false
    }
  }
}

function doSign() {
  formError.value = ''
  if (!signatureSettings.value.privateKey.trim()) {
    reportWarning('请填写或生成私钥')
    return
  }
  if (!inputText.value) {
    reportWarning('请输入待签名消息')
    return
  }

  try {
    outputText.value = signMessage(
      signatureSettings.value.algorithm,
      inputText.value,
      signatureSettings.value.privateKey,
    )
    signatureSettings.value.signatureInput = outputText.value
    ElMessage.success(`${signatureSettings.value.algorithm} 签名成功`)
  } catch (error) {
    outputText.value = ''
    reportError(`签名失败：${getErrorMessage(error, '请检查私钥和消息')}`)
  }
}

function doVerify() {
  formError.value = ''
  if (!signatureSettings.value.publicKey.trim()) {
    reportWarning('请填写或生成公钥')
    return
  }
  if (!signatureSettings.value.signatureInput.trim()) {
    reportWarning('请输入待验证签名')
    return
  }

  try {
    const valid = verifySignature(
      signatureSettings.value.algorithm,
      inputText.value,
      signatureSettings.value.signatureInput,
      signatureSettings.value.publicKey,
    )
    outputText.value = valid ? '验证通过' : '验证失败'
    if (valid) {
      ElMessage.success('签名验证通过')
    } else {
      reportWarning('签名验证失败：公钥、消息或签名不匹配')
    }
  } catch (error) {
    outputText.value = ''
    reportError(`验签失败：${getErrorMessage(error, '请检查公钥、签名和消息')}`)
  }
}

async function copyOutput() {
  formError.value = ''
  if (!outputText.value) {
    reportWarning('没有可复制的内容')
    return
  }
  try {
    await copyToClipboard(outputText.value)
    ElMessage.success('复制成功')
  } catch {
    reportError('复制失败')
  }
}

function clearAll() {
  inputText.value = ''
  outputText.value = ''
  signatureSettings.value.signatureInput = ''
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

.tool-form-alert {
  margin-bottom: 16px;
  padding: 12px 14px;
  color: var(--el-color-danger);
  background: var(--el-color-danger-light-9);
  border: 1px solid var(--el-color-danger-light-5);
  border-radius: 10px;
}

.tool-form-alert:focus {
  outline: 2px solid var(--el-color-danger);
  outline-offset: 2px;
}

.tool-form-alert strong {
  display: block;
  margin-bottom: 4px;
}

.tool-form-alert p {
  margin: 0;
  line-height: 1.55;
}

.settings-title {
  margin: 0 0 4px;
  color: var(--color-primary);
  font-size: 16px;
}

.type-switch {
  flex: 0 0 auto;
  max-width: 100%;
  overflow-x: auto;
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
  width: 290px;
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
