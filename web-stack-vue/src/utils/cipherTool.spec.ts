import forge from 'node-forge'
import CryptoJS from 'crypto-js'
import { createCipheriv } from 'node:crypto'
import { beforeAll, describe, expect, it } from 'vitest'
import {
  decryptAesGcmSiv,
  decryptAesGcm,
  decryptChaCha20Poly1305,
  decryptRsaAesGcmHybrid,
  decryptRsaPkcs1V15,
  decryptRsaOaepSha256,
  decryptX25519AesGcmHybrid,
  decryptXChaCha20Poly1305,
  encryptAesGcmSiv,
  encryptAesGcm,
  encryptChaCha20Poly1305,
  encryptRsaAesGcmHybrid,
  encryptRsaPkcs1V15,
  encryptRsaOaepSha256,
  encryptX25519AesGcmHybrid,
  encryptXChaCha20Poly1305,
  generateX25519KeyPair,
  getLegacyCipherPadding,
} from './cipherTool'

let publicKeyPem = ''
let privateKeyPem = ''

function arrayBufferToPem(buffer: ArrayBuffer, label: string): string {
  const base64 = Buffer.from(buffer).toString('base64')
  const lines = base64.match(/.{1,64}/g) ?? []
  return `-----BEGIN ${label}-----\n${lines.join('\n')}\n-----END ${label}-----`
}

beforeAll(() => {
  const keyPair = forge.pki.rsa.generateKeyPair({ bits: 1024, e: 0x10001 })
  publicKeyPem = forge.pki.publicKeyToPem(keyPair.publicKey)
  privateKeyPem = forge.pki.privateKeyToPem(keyPair.privateKey)
}, 30_000)

describe('RSA-OAEP-SHA-256', () => {
  it('使用 OAEP-SHA-256 加解密，而不是 PKCS#1 v1.5', () => {
    const ciphertext = encryptRsaOaepSha256(publicKeyPem, '斯塔克工具')

    expect(decryptRsaOaepSha256(privateKeyPem, ciphertext)).toBe('斯塔克工具')

    const privateKey = forge.pki.privateKeyFromPem(privateKeyPem)
    expect(() => privateKey.decrypt(forge.util.decode64(ciphertext)))
      .toThrow('Encryption block is invalid')
  })

  it('支持页面 Web Crypto 生成的 SPKI 公钥和 PKCS#8 私钥', async () => {
    const keyPair = await globalThis.crypto.subtle.generateKey(
      {
        name: 'RSA-OAEP',
        modulusLength: 1024,
        publicExponent: new Uint8Array([1, 0, 1]),
        hash: 'SHA-256',
      },
      true,
      ['encrypt', 'decrypt'],
    )
    const publicSpki = await globalThis.crypto.subtle.exportKey('spki', keyPair.publicKey)
    const privatePkcs8 = await globalThis.crypto.subtle.exportKey('pkcs8', keyPair.privateKey)
    const ciphertext = encryptRsaOaepSha256(
      arrayBufferToPem(publicSpki, 'PUBLIC KEY'),
      'Web Crypto 密钥',
    )

    expect(decryptRsaOaepSha256(arrayBufferToPem(privatePkcs8, 'PRIVATE KEY'), ciphertext))
      .toBe('Web Crypto 密钥')
  })

  it('提供独立的 PKCS#1 v1.5 旧版兼容模式', () => {
    const ciphertext = encryptRsaPkcs1V15(publicKeyPem, '旧系统密文')

    expect(decryptRsaPkcs1V15(privateKeyPem, ciphertext)).toBe('旧系统密文')
    expect(() => decryptRsaOaepSha256(privateKeyPem, ciphertext)).toThrow()
  })
})

describe('AES-GCM', () => {
  const key = '0123456789abcdef'

  it('每次生成不同的 IV，并将 IV 和认证标签随密文一起输出', () => {
    const first = encryptAesGcm('待加密内容', key, 'base64')
    const second = encryptAesGcm('待加密内容', key, 'base64')

    expect(first).not.toBe(second)
    expect(decryptAesGcm(first, key, 'base64')).toBe('待加密内容')
  })

  it('密文被篡改时拒绝解密', () => {
    const ciphertext = encryptAesGcm('完整内容', key, 'hex')
    const last = ciphertext.at(-1)
    const tampered = ciphertext.slice(0, -1) + (last === '0' ? '1' : '0')

    expect(() => decryptAesGcm(tampered, key, 'hex')).toThrow('密文校验失败')
  })
})

describe('CryptoJS 传统模式填充', () => {
  it('CBC/ECB 使用 PKCS#7，CTR/CFB 不添加填充', () => {
    expect(getLegacyCipherPadding('CBC')).toBe(CryptoJS.pad.Pkcs7)
    expect(getLegacyCipherPadding('ECB')).toBe(CryptoJS.pad.Pkcs7)
    expect(getLegacyCipherPadding('CTR')).toBe(CryptoJS.pad.NoPadding)
    expect(getLegacyCipherPadding('CFB')).toBe(CryptoJS.pad.NoPadding)
  })

  it.each(['CTR', 'CFB'] as const)('%s 单字节密文与 Node.js 标准实现一致', (mode) => {
    const key = CryptoJS.enc.Utf8.parse('0123456789abcdef')
    const iv = CryptoJS.enc.Utf8.parse('abcdef0123456789')
    const ciphertext = CryptoJS.AES.encrypt('A', key, {
      mode: CryptoJS.mode[mode],
      iv,
      padding: getLegacyCipherPadding(mode),
    }).ciphertext

    const nodeCipher = createCipheriv(
      `aes-128-${mode.toLowerCase()}`,
      Buffer.from('0123456789abcdef'),
      Buffer.from('abcdef0123456789'),
    )
    const expected = Buffer.concat([nodeCipher.update('A', 'utf8'), nodeCipher.final()])

    expect(ciphertext.sigBytes).toBe(1)
    expect(ciphertext.toString(CryptoJS.enc.Hex)).toBe(expected.toString('hex'))
  })
})

describe('ChaCha20-Poly1305', () => {
  const key = '0123456789abcdef0123456789abcdef'

  it('随机生成 Nonce，并拒绝被篡改的密文', () => {
    const first = encryptChaCha20Poly1305('跨平台加密', key, 'base64')
    const second = encryptChaCha20Poly1305('跨平台加密', key, 'base64')

    expect(first).not.toBe(second)
    expect(decryptChaCha20Poly1305(first, key, 'base64')).toBe('跨平台加密')
    const tampered = first.slice(0, -1) + (first.endsWith('A') ? 'B' : 'A')
    expect(() => decryptChaCha20Poly1305(tampered, key, 'base64')).toThrow()
  })
})

describe('XChaCha20-Poly1305 与 AES-GCM-SIV', () => {
  const key = '0123456789abcdef0123456789abcdef'

  it('XChaCha20-Poly1305 随机生成 24 字节 Nonce 并校验密文', () => {
    const first = encryptXChaCha20Poly1305('扩展 Nonce 加密', key, 'base64')
    const second = encryptXChaCha20Poly1305('扩展 Nonce 加密', key, 'base64')

    expect(first).not.toBe(second)
    expect(decryptXChaCha20Poly1305(first, key, 'base64')).toBe('扩展 Nonce 加密')
    const tampered = first.slice(0, -1) + (first.endsWith('A') ? 'B' : 'A')
    expect(() => decryptXChaCha20Poly1305(tampered, key, 'base64')).toThrow()
  })

  it('AES-GCM-SIV 随机生成 Nonce 并校验密文', () => {
    const first = encryptAesGcmSiv('抗随机数误用加密', key, 'hex')
    const second = encryptAesGcmSiv('抗随机数误用加密', key, 'hex')

    expect(first).not.toBe(second)
    expect(decryptAesGcmSiv(first, key, 'hex')).toBe('抗随机数误用加密')
    const tampered = first.slice(0, -1) + (first.endsWith('0') ? '1' : '0')
    expect(() => decryptAesGcmSiv(tampered, key, 'hex')).toThrow()
  })
})

describe('RSA-OAEP + AES-GCM 混合加密', () => {
  it('支持超过 RSA 单次长度限制的内容，并拒绝篡改', () => {
    const plaintext = '混合加密内容'.repeat(100)
    const ciphertext = encryptRsaAesGcmHybrid(publicKeyPem, plaintext)

    expect(decryptRsaAesGcmHybrid(privateKeyPem, ciphertext)).toBe(plaintext)
    const tampered = ciphertext.slice(0, -1) + (ciphertext.endsWith('A') ? 'B' : 'A')
    expect(() => decryptRsaAesGcmHybrid(
      privateKeyPem,
      tampered,
    )).toThrow()
  })
})

describe('X25519 + AES-GCM 混合加密', () => {
  it('支持任意长度内容，并使用临时密钥对生成不同密文', () => {
    const recipient = generateX25519KeyPair()
    const plaintext = 'X25519 混合加密内容'.repeat(80)
    const first = encryptX25519AesGcmHybrid(recipient.publicKey, plaintext)
    const second = encryptX25519AesGcmHybrid(recipient.publicKey, plaintext)

    expect(first).not.toBe(second)
    expect(decryptX25519AesGcmHybrid(recipient.privateKey, first)).toBe(plaintext)
    const tampered = first.slice(0, -1) + (first.endsWith('A') ? 'B' : 'A')
    expect(() => decryptX25519AesGcmHybrid(recipient.privateKey, tampered)).toThrow()
  })
})
