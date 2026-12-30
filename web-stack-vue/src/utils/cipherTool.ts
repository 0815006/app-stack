import { gcm, gcmsiv } from '@noble/ciphers/aes.js'
import { chacha20poly1305, xchacha20poly1305 } from '@noble/ciphers/chacha.js'
import { randomBytes } from '@noble/ciphers/utils.js'
import { x25519 } from '@noble/curves/ed25519.js'
import { hkdf } from '@noble/hashes/hkdf.js'
import { sha256 } from '@noble/hashes/sha2.js'
import { bytesToHex, hexToBytes } from '@noble/hashes/utils.js'
import CryptoJS from 'crypto-js'
import forge from 'node-forge'
import {
  binaryToBytes,
  bytesToBinary,
  bytesToText,
  concatBytes,
  decodeCipherBytes,
  encodeCipherBytes,
  keyToBytes,
  textToBytes,
} from './cryptoBytes'
import type { CipherEncoding, KeyInput } from './cryptoBytes'

export type { CipherEncoding } from './cryptoBytes'
export type LegacyCipherMode = 'CBC' | 'ECB' | 'CTR' | 'CFB'

const AES_GCM_IV_BYTES = 12
const AES_GCM_TAG_BYTES = 16
const AES_GCM_TAG_BITS = AES_GCM_TAG_BYTES * 8
const CHACHA_KEY_BYTES = 32
const CHACHA_NONCE_BYTES = 12
const XCHACHA_NONCE_BYTES = 24
const AES_GCM_SIV_NONCE_BYTES = 12
const RSA_AES_GCM_PREFIX = 'STG-HYBRID-1'
const X25519_AES_GCM_PREFIX = 'STG-X25519-AES-GCM-1'

/** CBC/ECB 需要分组填充；CTR/CFB 属于流式模式，必须保持明文长度。 */
export function getLegacyCipherPadding(mode: LegacyCipherMode) {
  return mode === 'CBC' || mode === 'ECB'
    ? CryptoJS.pad.Pkcs7
    : CryptoJS.pad.NoPadding
}

function oaepOptions() {
  return {
    md: forge.md.sha256.create(),
    mgf1: { md: forge.md.sha256.create() },
  }
}

function encodeBytes(bytes: string, encoding: CipherEncoding): string {
  return encoding === 'hex' ? forge.util.bytesToHex(bytes) : forge.util.encode64(bytes)
}

function decodeBytes(text: string, encoding: CipherEncoding): string {
  const compact = text.replace(/\s/g, '')
  if (!compact) {
    throw new Error('密文不能为空')
  }

  if (encoding === 'hex') {
    if (compact.length % 2 !== 0 || !/^[0-9a-fA-F]+$/.test(compact)) {
      throw new Error('密文不是有效的 Hex 格式')
    }
    return forge.util.hexToBytes(compact)
  }

  if (compact.length % 4 === 1 || !/^[A-Za-z0-9+/]*={0,2}$/.test(compact)) {
    throw new Error('密文不是有效的 Base64 格式')
  }
  return forge.util.decode64(compact)
}

function parsePublicKey(publicKeyPem: string): forge.pki.rsa.PublicKey {
  try {
    return forge.pki.publicKeyFromPem(publicKeyPem.trim())
  } catch {
    throw new Error('公钥无效，请粘贴 PEM 格式的 RSA 公钥')
  }
}

function parsePrivateKey(privateKeyPem: string): forge.pki.rsa.PrivateKey {
  try {
    return forge.pki.privateKeyFromPem(privateKeyPem.trim())
  } catch {
    throw new Error('私钥无效，请粘贴 PEM 格式的 RSA 私钥')
  }
}

/** 使用 RSA-OAEP-SHA-256 加密 UTF-8 文本，输出 Base64 密文。 */
export function encryptRsaOaepSha256(publicKeyPem: string, plaintext: string): string {
  const publicKey = parsePublicKey(publicKeyPem)

  try {
    const encrypted = publicKey.encrypt(
      forge.util.encodeUtf8(plaintext),
      'RSA-OAEP',
      oaepOptions(),
    )
    return forge.util.encode64(encrypted)
  } catch {
    throw new Error('RSA-OAEP-SHA-256 加密失败，请检查密钥长度和明文大小')
  }
}

/** 使用 RSA-OAEP-SHA-256 解密 Base64 密文。 */
export function decryptRsaOaepSha256(privateKeyPem: string, ciphertextBase64: string): string {
  const privateKey = parsePrivateKey(privateKeyPem)

  try {
    const plaintext = privateKey.decrypt(
      decodeBytes(ciphertextBase64, 'base64'),
      'RSA-OAEP',
      oaepOptions(),
    )
    return forge.util.decodeUtf8(plaintext)
  } catch {
    throw new Error('RSA-OAEP-SHA-256 解密失败：私钥不匹配或密文已损坏')
  }
}

/** 使用旧版 RSAES-PKCS1-v1_5 加密，供旧系统密文兼容使用。 */
export function encryptRsaPkcs1V15(publicKeyPem: string, plaintext: string): string {
  const publicKey = parsePublicKey(publicKeyPem)

  try {
    const encrypted = publicKey.encrypt(
      forge.util.encodeUtf8(plaintext),
      'RSAES-PKCS1-V1_5',
    )
    return forge.util.encode64(encrypted)
  } catch {
    throw new Error('RSA-PKCS#1 v1.5 加密失败，请检查密钥长度和明文大小')
  }
}

/** 使用旧版 RSAES-PKCS1-v1_5 解密，只用于读取旧系统密文。 */
export function decryptRsaPkcs1V15(privateKeyPem: string, ciphertextBase64: string): string {
  const privateKey = parsePrivateKey(privateKeyPem)

  try {
    const plaintext = privateKey.decrypt(
      decodeBytes(ciphertextBase64, 'base64'),
      'RSAES-PKCS1-V1_5',
    )
    return forge.util.decodeUtf8(plaintext)
  } catch {
    throw new Error('RSA-PKCS#1 v1.5 解密失败：私钥不匹配或密文已损坏')
  }
}

/**
 * 使用 AES-GCM 加密文本。密文载荷固定为 IV + 密文 + 16 字节认证标签。
 */
export function encryptAesGcm(
  plaintext: string,
  keyInput: KeyInput,
  encoding: CipherEncoding,
): string {
  const keyBytes = keyToBytes(keyInput)
  if (![16, 24, 32].includes(keyBytes.length)) {
    throw new Error('AES-GCM 密钥必须为 16、24 或 32 字节')
  }
  const key = bytesToBinary(keyBytes)

  const iv = forge.random.getBytesSync(AES_GCM_IV_BYTES)
  const cipher = forge.cipher.createCipher('AES-GCM', key)
  cipher.start({ iv, tagLength: AES_GCM_TAG_BITS })
  cipher.update(forge.util.createBuffer(forge.util.encodeUtf8(plaintext)))
  if (!cipher.finish()) {
    throw new Error('AES-GCM 加密失败')
  }

  return encodeBytes(iv + cipher.output.getBytes() + cipher.mode.tag.getBytes(), encoding)
}

/** 解密 AES-GCM 载荷；密文或认证标签被修改时拒绝返回明文。 */
export function decryptAesGcm(
  payloadText: string,
  keyInput: KeyInput,
  encoding: CipherEncoding,
): string {
  const keyBytes = keyToBytes(keyInput)
  if (![16, 24, 32].includes(keyBytes.length)) {
    throw new Error('AES-GCM 密钥必须为 16、24 或 32 字节')
  }
  const key = bytesToBinary(keyBytes)

  const payload = decodeBytes(payloadText, encoding)
  if (payload.length < AES_GCM_IV_BYTES + AES_GCM_TAG_BYTES) {
    throw new Error('AES-GCM 密文格式不完整')
  }

  const iv = payload.slice(0, AES_GCM_IV_BYTES)
  const tag = payload.slice(-AES_GCM_TAG_BYTES)
  const ciphertext = payload.slice(AES_GCM_IV_BYTES, -AES_GCM_TAG_BYTES)
  const decipher = forge.cipher.createDecipher('AES-GCM', key)
  decipher.start({
    iv,
    tagLength: AES_GCM_TAG_BITS,
    tag: forge.util.createBuffer(tag),
  })
  decipher.update(forge.util.createBuffer(ciphertext))
  if (!decipher.finish()) {
    throw new Error('密文校验失败：密钥不正确或密文已被篡改')
  }
  return forge.util.decodeUtf8(decipher.output.getBytes())
}

/** 使用 ChaCha20-Poly1305 加密文本，载荷固定为 Nonce + 密文 + 认证标签。 */
export function encryptChaCha20Poly1305(
  plaintext: string,
  keyInput: KeyInput,
  encoding: CipherEncoding,
): string {
  const key = keyToBytes(keyInput)
  if (key.length !== CHACHA_KEY_BYTES) {
    throw new Error('ChaCha20-Poly1305 密钥必须为 32 字节')
  }

  const nonce = randomBytes(CHACHA_NONCE_BYTES)
  const sealed = chacha20poly1305(key, nonce).encrypt(textToBytes(plaintext))
  return encodeCipherBytes(concatBytes(nonce, sealed), encoding)
}

/** 解密 ChaCha20-Poly1305 载荷；认证失败时不返回明文。 */
export function decryptChaCha20Poly1305(
  payloadText: string,
  keyInput: KeyInput,
  encoding: CipherEncoding,
): string {
  const key = keyToBytes(keyInput)
  if (key.length !== CHACHA_KEY_BYTES) {
    throw new Error('ChaCha20-Poly1305 密钥必须为 32 字节')
  }

  const payload = decodeCipherBytes(payloadText, encoding)
  if (payload.length < CHACHA_NONCE_BYTES + AES_GCM_TAG_BYTES) {
    throw new Error('ChaCha20-Poly1305 密文格式不完整')
  }
  const nonce = payload.slice(0, CHACHA_NONCE_BYTES)
  const sealed = payload.slice(CHACHA_NONCE_BYTES)

  try {
    return bytesToText(chacha20poly1305(key, nonce).decrypt(sealed))
  } catch {
    throw new Error('密文校验失败：密钥不正确或密文已被篡改')
  }
}

/** 使用 XChaCha20-Poly1305 加密文本，载荷固定为 24 字节 Nonce + 密文与标签。 */
export function encryptXChaCha20Poly1305(
  plaintext: string,
  keyInput: KeyInput,
  encoding: CipherEncoding,
): string {
  const key = keyToBytes(keyInput)
  if (key.length !== CHACHA_KEY_BYTES) {
    throw new Error('XChaCha20-Poly1305 密钥必须为 32 字节')
  }

  const nonce = randomBytes(XCHACHA_NONCE_BYTES)
  const sealed = xchacha20poly1305(key, nonce).encrypt(textToBytes(plaintext))
  return encodeCipherBytes(concatBytes(nonce, sealed), encoding)
}

/** 解密 XChaCha20-Poly1305 载荷；认证失败时不返回明文。 */
export function decryptXChaCha20Poly1305(
  payloadText: string,
  keyInput: KeyInput,
  encoding: CipherEncoding,
): string {
  const key = keyToBytes(keyInput)
  if (key.length !== CHACHA_KEY_BYTES) {
    throw new Error('XChaCha20-Poly1305 密钥必须为 32 字节')
  }

  const payload = decodeCipherBytes(payloadText, encoding)
  if (payload.length < XCHACHA_NONCE_BYTES + AES_GCM_TAG_BYTES) {
    throw new Error('XChaCha20-Poly1305 密文格式不完整')
  }
  const nonce = payload.slice(0, XCHACHA_NONCE_BYTES)
  const sealed = payload.slice(XCHACHA_NONCE_BYTES)

  try {
    return bytesToText(xchacha20poly1305(key, nonce).decrypt(sealed))
  } catch {
    throw new Error('密文校验失败：密钥不正确或密文已被篡改')
  }
}

/** 使用 AES-GCM-SIV 加密文本，载荷固定为 12 字节 Nonce + 密文与标签。 */
export function encryptAesGcmSiv(
  plaintext: string,
  keyInput: KeyInput,
  encoding: CipherEncoding,
): string {
  const key = keyToBytes(keyInput)
  if (![16, 24, 32].includes(key.length)) {
    throw new Error('AES-GCM-SIV 密钥必须为 16、24 或 32 字节')
  }

  const nonce = randomBytes(AES_GCM_SIV_NONCE_BYTES)
  const sealed = gcmsiv(key, nonce).encrypt(textToBytes(plaintext))
  return encodeCipherBytes(concatBytes(nonce, sealed), encoding)
}

/** 解密 AES-GCM-SIV 载荷；认证失败时不返回明文。 */
export function decryptAesGcmSiv(
  payloadText: string,
  keyInput: KeyInput,
  encoding: CipherEncoding,
): string {
  const key = keyToBytes(keyInput)
  if (![16, 24, 32].includes(key.length)) {
    throw new Error('AES-GCM-SIV 密钥必须为 16、24 或 32 字节')
  }

  const payload = decodeCipherBytes(payloadText, encoding)
  if (payload.length < AES_GCM_SIV_NONCE_BYTES + AES_GCM_TAG_BYTES) {
    throw new Error('AES-GCM-SIV 密文格式不完整')
  }
  const nonce = payload.slice(0, AES_GCM_SIV_NONCE_BYTES)
  const sealed = payload.slice(AES_GCM_SIV_NONCE_BYTES)

  try {
    return bytesToText(gcmsiv(key, nonce).decrypt(sealed))
  } catch {
    throw new Error('密文校验失败：密钥不正确或密文已被篡改')
  }
}

/** 使用 RSA-OAEP-SHA-256 包裹随机 AES-256 密钥，再用 AES-GCM 加密任意长度文本。 */
export function encryptRsaAesGcmHybrid(publicKeyPem: string, plaintext: string): string {
  const publicKey = parsePublicKey(publicKeyPem)
  const aesKey = bytesToBinary(randomBytes(32))
  const iv = bytesToBinary(randomBytes(AES_GCM_IV_BYTES))
  const cipher = forge.cipher.createCipher('AES-GCM', aesKey)
  cipher.start({ iv, tagLength: AES_GCM_TAG_BITS })
  cipher.update(forge.util.createBuffer(forge.util.encodeUtf8(plaintext)))
  if (!cipher.finish()) {
    throw new Error('AES-GCM 加密失败')
  }

  const wrappedKey = publicKey.encrypt(aesKey, 'RSA-OAEP', oaepOptions())
  const payload = concatBytes(
    binaryToBytes(iv),
    binaryToBytes(cipher.output.getBytes()),
    binaryToBytes(cipher.mode.tag.getBytes()),
  )
  return `${RSA_AES_GCM_PREFIX}.${forge.util.encode64(wrappedKey)}.`
    + encodeCipherBytes(payload, 'base64')
}

/** 解密 RSA-OAEP + AES-GCM 混合密文。 */
export function decryptRsaAesGcmHybrid(privateKeyPem: string, ciphertext: string): string {
  const privateKey = parsePrivateKey(privateKeyPem)
  const parts = ciphertext.trim().split('.')
  if (parts.length !== 3 || parts[0] !== RSA_AES_GCM_PREFIX) {
    throw new Error('混合密文格式无效')
  }

  try {
    const wrappedKey = bytesToBinary(decodeCipherBytes(parts[1], 'base64'))
    const aesKey = privateKey.decrypt(wrappedKey, 'RSA-OAEP', oaepOptions())
    const payload = decodeCipherBytes(parts[2], 'base64')
    if (payload.length < AES_GCM_IV_BYTES + AES_GCM_TAG_BYTES) {
      throw new Error('payload')
    }

    const iv = bytesToBinary(payload.slice(0, AES_GCM_IV_BYTES))
    const ciphertextBytes = bytesToBinary(payload.slice(AES_GCM_IV_BYTES, -AES_GCM_TAG_BYTES))
    const tag = bytesToBinary(payload.slice(-AES_GCM_TAG_BYTES))
    const decipher = forge.cipher.createDecipher('AES-GCM', aesKey)
    decipher.start({
      iv,
      tagLength: AES_GCM_TAG_BITS,
      tag: forge.util.createBuffer(tag),
    })
    decipher.update(forge.util.createBuffer(ciphertextBytes))
    if (!decipher.finish()) {
      throw new Error('tag')
    }
    return forge.util.decodeUtf8(decipher.output.getBytes())
  } catch {
    throw new Error('混合密文解密失败：私钥不匹配或密文已损坏')
  }
}

export interface X25519KeyPair {
  publicKey: string
  privateKey: string
}

function parseX25519Key(keyText: string, label: string): Uint8Array {
  const compact = keyText.replace(/\s/g, '')
  if (!/^[0-9a-fA-F]{64}$/.test(compact)) {
    throw new Error(`${label}必须是 64 位 Hex 格式`)
  }
  return hexToBytes(compact)
}

/** 生成 X25519 密钥对，公钥和私钥均以 32 字节 Hex 表示。 */
export function generateX25519KeyPair(): X25519KeyPair {
  const keyPair = x25519.keygen()
  return {
    publicKey: bytesToHex(keyPair.publicKey),
    privateKey: bytesToHex(keyPair.secretKey),
  }
}

/** 使用接收方 X25519 公钥、临时密钥对和 AES-256-GCM 加密任意长度文本。 */
export function encryptX25519AesGcmHybrid(publicKeyText: string, plaintext: string): string {
  const recipientPublicKey = parseX25519Key(publicKeyText, 'X25519 公钥')
  const ephemeralKeyPair = x25519.keygen()

  try {
    const sharedSecret = x25519.getSharedSecret(
      ephemeralKeyPair.secretKey,
      recipientPublicKey,
    )
    const aesKey = hkdf(
      sha256,
      sharedSecret,
      ephemeralKeyPair.publicKey,
      textToBytes(X25519_AES_GCM_PREFIX),
      32,
    )
    const nonce = randomBytes(AES_GCM_IV_BYTES)
    const sealed = gcm(aesKey, nonce).encrypt(textToBytes(plaintext))
    const payload = encodeCipherBytes(concatBytes(nonce, sealed), 'base64')
    return `${X25519_AES_GCM_PREFIX}.${bytesToHex(ephemeralKeyPair.publicKey)}.${payload}`
  } catch {
    throw new Error('X25519 混合加密失败，请检查公钥和输入内容')
  }
}

/** 解密 X25519 + AES-256-GCM 混合密文；认证失败时不返回明文。 */
export function decryptX25519AesGcmHybrid(privateKeyText: string, ciphertext: string): string {
  const privateKey = parseX25519Key(privateKeyText, 'X25519 私钥')
  const parts = ciphertext.trim().split('.')
  if (parts.length !== 3 || parts[0] !== X25519_AES_GCM_PREFIX) {
    throw new Error('X25519 混合密文格式无效')
  }

  try {
    const ephemeralPublicKey = parseX25519Key(parts[1], '临时 X25519 公钥')
    const payload = decodeCipherBytes(parts[2], 'base64')
    if (payload.length < AES_GCM_IV_BYTES + AES_GCM_TAG_BYTES) {
      throw new Error('payload')
    }

    const sharedSecret = x25519.getSharedSecret(privateKey, ephemeralPublicKey)
    const aesKey = hkdf(
      sha256,
      sharedSecret,
      ephemeralPublicKey,
      textToBytes(X25519_AES_GCM_PREFIX),
      32,
    )
    const nonce = payload.slice(0, AES_GCM_IV_BYTES)
    const sealed = payload.slice(AES_GCM_IV_BYTES)
    return bytesToText(gcm(aesKey, nonce).decrypt(sealed))
  } catch {
    throw new Error('X25519 混合密文解密失败：私钥不匹配或密文已损坏')
  }
}
