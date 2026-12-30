import { describe, expect, it } from 'vitest'
import {
  decryptSm2,
  decryptSm4Cbc,
  decryptSm4Gcm,
  encryptSm2,
  encryptSm4Cbc,
  encryptSm4Gcm,
  generateSm2KeyPair,
} from './smCrypto'

describe('SM2', () => {
  it('生成密钥并完成加解密', () => {
    const keyPair = generateSm2KeyPair()
    const ciphertext = encryptSm2('国密非对称加密', keyPair.publicKey)

    expect(decryptSm2(ciphertext, keyPair.privateKey)).toBe('国密非对称加密')
  })
})

describe('SM4', () => {
  const key = '0123456789abcdef'
  const iv = 'abcdef0123456789'

  it('GCM 随机生成 IV，并拒绝被篡改的密文', () => {
    const first = encryptSm4Gcm('国密认证加密', key, 'base64')
    const second = encryptSm4Gcm('国密认证加密', key, 'base64')

    expect(first).not.toBe(second)
    expect(decryptSm4Gcm(first, key, 'base64')).toBe('国密认证加密')
    const tampered = first.slice(0, -1) + (first.endsWith('A') ? 'B' : 'A')
    expect(() => decryptSm4Gcm(tampered, key, 'base64')).toThrow()
  })

  it('CBC 使用调用方提供的 IV 完成加解密', () => {
    const ciphertext = encryptSm4Cbc('国密兼容加密', key, iv, 'hex')

    expect(decryptSm4Cbc(ciphertext, key, iv, 'hex')).toBe('国密兼容加密')
  })
})
