import { pbkdf2Sync } from 'node:crypto'
import { describe, expect, it } from 'vitest'
import { decryptAesGcm, encryptAesGcm } from './cipherTool'
import { decodeKeyText } from './cryptoBytes'
import { deriveKey } from './keyDerivationTool'

describe('密钥派生', () => {
  it('PBKDF2-HMAC-SHA256 与 Node.js 标准实现一致', async () => {
    const expected = pbkdf2Sync('password', 'saltsalt', 2, 32, 'sha256').toString('hex')
    const actual = await deriveKey(
      'PBKDF2-HMAC-SHA256',
      'password',
      'saltsalt',
      32,
      { iterations: 2 },
    )

    expect(actual).toBe(expected)
  })

  it('PBKDF2-HMAC-SHA512 支持 Base64 输出', async () => {
    const expected = pbkdf2Sync('password', 'saltsalt', 2, 32, 'sha512').toString('base64')
    const actual = await deriveKey(
      'PBKDF2-HMAC-SHA512',
      'password',
      'saltsalt',
      32,
      { iterations: 2 },
      'base64',
    )

    expect(actual).toBe(expected)
  })

  it('Argon2id 输出长度正确且盐变化会产生不同密钥', async () => {
    const options = { memoryKiB: 8192, timeCost: 1, parallelism: 1 }
    const first = await deriveKey('Argon2id', 'password', 'saltsalt', 32, options)
    const repeated = await deriveKey('Argon2id', 'password', 'saltsalt', 32, options)
    const differentSalt = await deriveKey('Argon2id', 'password', 'salt1234', 32, options)

    expect(first).toHaveLength(64)
    expect(repeated).toBe(first)
    expect(differentSalt).not.toBe(first)
  })

  it('Hex 派生结果解码后可直接作为 AES-256-GCM 密钥', async () => {
    const derived = await deriveKey(
      'PBKDF2-HMAC-SHA256',
      'password',
      'saltsalt',
      32,
      { iterations: 2 },
    )
    const keyBytes = decodeKeyText(derived, 'hex')
    const ciphertext = encryptAesGcm('派生密钥联动', keyBytes, 'base64')

    expect(decryptAesGcm(ciphertext, keyBytes, 'base64')).toBe('派生密钥联动')
  })
})
