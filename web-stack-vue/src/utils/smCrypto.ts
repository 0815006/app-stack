import { randomBytes } from '@noble/ciphers/utils.js'
import { sm2, sm4 } from 'sm-crypto-v2'
import {
  bytesToText,
  concatBytes,
  decodeCipherBytes,
  encodeCipherBytes,
  keyToBytes,
  textToBytes,
} from './cryptoBytes'
import type { CipherEncoding, KeyInput } from './cryptoBytes'

const SM4_KEY_BYTES = 16
const SM4_IV_BYTES = 16
const SM4_GCM_NONCE_BYTES = 12
const SM4_GCM_TAG_BYTES = 16

function getSm4Key(keyInput: KeyInput): Uint8Array {
  const key = keyToBytes(keyInput)
  if (key.length !== SM4_KEY_BYTES) {
    throw new Error('SM4 密钥必须为 16 字节')
  }
  return key
}

function getSm4Iv(ivText: string): Uint8Array {
  const iv = textToBytes(ivText)
  if (iv.length !== SM4_IV_BYTES) {
    throw new Error('SM4-CBC IV 按 UTF-8 编码后必须为 16 字节')
  }
  return iv
}

export interface Sm2KeyPair {
  publicKey: string
  privateKey: string
}

export function generateSm2KeyPair(): Sm2KeyPair {
  return sm2.generateKeyPairHex()
}

/** 使用 SM2 公钥加密 UTF-8 文本，密文格式为 C1C3C2 Hex。 */
export function encryptSm2(plaintext: string, publicKey: string): string {
  const normalizedKey = publicKey.trim().toLowerCase()
  if (!sm2.verifyPublicKey(normalizedKey)) {
    throw new Error('SM2 公钥无效')
  }

  try {
    return sm2.doEncrypt(plaintext, normalizedKey, 1)
  } catch {
    throw new Error('SM2 加密失败，请检查公钥和输入内容')
  }
}

/** 解密 SM2 C1C3C2 Hex 密文。 */
export function decryptSm2(ciphertext: string, privateKey: string): string {
  const normalizedCiphertext = ciphertext.replace(/\s/g, '').toLowerCase()
  if (!normalizedCiphertext || !/^[0-9a-f]+$/.test(normalizedCiphertext)) {
    throw new Error('SM2 密文不是有效的 Hex 格式')
  }

  try {
    const plaintext = sm2.doDecrypt(
      normalizedCiphertext,
      privateKey.trim(),
      1,
      { output: 'string' },
    )
    if (!plaintext) {
      throw new Error('empty')
    }
    return plaintext
  } catch {
    throw new Error('SM2 解密失败：私钥不匹配或密文已损坏')
  }
}

/** 使用 SM4-GCM 加密文本，载荷固定为 12 字节 IV + 密文 + 16 字节认证标签。 */
export function encryptSm4Gcm(
  plaintext: string,
  keyInput: KeyInput,
  encoding: CipherEncoding,
): string {
  const key = getSm4Key(keyInput)
  const iv = randomBytes(SM4_GCM_NONCE_BYTES)
  const encrypted = sm4.encrypt(plaintext, key, {
    mode: 'gcm',
    iv,
    output: 'array',
  })
  return encodeCipherBytes(concatBytes(iv, encrypted.output, encrypted.tag), encoding)
}

/** 解密 SM4-GCM 载荷；认证失败时不返回明文。 */
export function decryptSm4Gcm(
  payloadText: string,
  keyInput: KeyInput,
  encoding: CipherEncoding,
): string {
  const key = getSm4Key(keyInput)
  const payload = decodeCipherBytes(payloadText, encoding)
  if (payload.length < SM4_GCM_NONCE_BYTES + SM4_GCM_TAG_BYTES) {
    throw new Error('SM4-GCM 密文格式不完整')
  }

  try {
    const iv = payload.slice(0, SM4_GCM_NONCE_BYTES)
    const ciphertext = payload.slice(SM4_GCM_NONCE_BYTES, -SM4_GCM_TAG_BYTES)
    const tag = payload.slice(-SM4_GCM_TAG_BYTES)
    const plaintext = sm4.decrypt(ciphertext, key, {
      mode: 'gcm',
      iv,
      tag,
      output: 'array',
    })
    return bytesToText(plaintext)
  } catch {
    throw new Error('密文校验失败：密钥不正确或密文已被篡改')
  }
}

/** 使用调用方提供的 IV 执行 SM4-CBC 加密。 */
export function encryptSm4Cbc(
  plaintext: string,
  keyInput: KeyInput,
  ivText: string,
  encoding: CipherEncoding,
): string {
  const key = getSm4Key(keyInput)
  const iv = getSm4Iv(ivText)
  const encrypted = sm4.encrypt(plaintext, key, {
    mode: 'cbc',
    iv,
    output: 'array',
  })
  return encodeCipherBytes(encrypted, encoding)
}

/** 使用相同 IV 执行 SM4-CBC 解密。 */
export function decryptSm4Cbc(
  ciphertextText: string,
  keyInput: KeyInput,
  ivText: string,
  encoding: CipherEncoding,
): string {
  const key = getSm4Key(keyInput)
  const iv = getSm4Iv(ivText)
  const ciphertext = decodeCipherBytes(ciphertextText, encoding)

  try {
    const plaintext = sm4.decrypt(ciphertext, key, {
      mode: 'cbc',
      iv,
      output: 'array',
    })
    return bytesToText(plaintext)
  } catch {
    throw new Error('SM4-CBC 解密失败：密钥、IV 或密文不匹配')
  }
}
