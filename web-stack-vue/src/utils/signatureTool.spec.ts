import { beforeAll, describe, expect, it } from 'vitest'
import {
  generateSignatureKeyPair,
  signMessage,
  verifySignature,
} from './signatureTool'
import type { SignatureAlgorithm, SignatureKeyPair } from './signatureTool'

const keyPairs = new Map<SignatureAlgorithm, SignatureKeyPair>()

beforeAll(async () => {
  const algorithms: SignatureAlgorithm[] = ['RSA-PSS-SHA-256', 'ECDSA-P-256', 'Ed25519']
  for (const algorithm of algorithms) {
    keyPairs.set(algorithm, await generateSignatureKeyPair(algorithm))
  }
})

describe('数字签名', () => {
  it.each<SignatureAlgorithm>(['RSA-PSS-SHA-256', 'ECDSA-P-256', 'Ed25519'])(
    '%s 可以生成并验证签名',
    (algorithm) => {
      const keys = keyPairs.get(algorithm)
      if (!keys) throw new Error('测试密钥尚未生成')
      const message = '斯塔克工具数字签名'
      const signature = signMessage(algorithm, message, keys.privateKey)

      expect(verifySignature(algorithm, message, signature, keys.publicKey)).toBe(true)
      expect(verifySignature(algorithm, `${message}（已修改）`, signature, keys.publicKey)).toBe(false)

      const tampered = (signature.startsWith('A') ? 'B' : 'A') + signature.slice(1)
      expect(verifySignature(algorithm, message, tampered, keys.publicKey)).toBe(false)
    },
  )

  it('格式错误会抛出明确错误，而不是伪装成验签不通过', () => {
    const keys = keyPairs.get('Ed25519')
    if (!keys) throw new Error('测试密钥尚未生成')

    expect(() => verifySignature('Ed25519', '消息', '***', keys.publicKey))
      .toThrow('签名不是有效的 Base64 格式')
    expect(() => verifySignature('Ed25519', '消息', 'AAAA', '1234'))
      .toThrow('Ed25519 公钥必须是 32 字节 Hex')
  })
})
