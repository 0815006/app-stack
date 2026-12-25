import forge from 'node-forge'
import { beforeAll, describe, expect, it } from 'vitest'
import { encryptAuthPayload } from './authCrypto'

let keyPair: forge.pki.rsa.KeyPair
let publicKeySpki: string

beforeAll(() => {
  keyPair = forge.pki.rsa.generateKeyPair({ bits: 1024, e: 0x10001 })
  const publicDer = forge.asn1.toDer(forge.pki.publicKeyToAsn1(keyPair.publicKey)).getBytes()
  publicKeySpki = forge.util.encode64(publicDer)
}, 30_000)

function decryptEnvelope(envelope: Awaited<ReturnType<typeof encryptAuthPayload>>) {
  const aesKey = keyPair.privateKey.decrypt(forge.util.decode64(envelope.wrappedKey), 'RSA-OAEP', {
    md: forge.md.sha256.create(),
    mgf1: { md: forge.md.sha256.create() },
  })
  const encrypted = forge.util.decode64(envelope.ciphertext)
  const tagLength = 16
  const decipher = forge.cipher.createDecipher('AES-GCM', aesKey)
  decipher.start({
    iv: forge.util.decode64(envelope.iv),
    tagLength: 128,
    tag: forge.util.createBuffer(encrypted.slice(-tagLength)),
  })
  decipher.update(forge.util.createBuffer(encrypted.slice(0, -tagLength)))
  expect(decipher.finish()).toBe(true)
  return JSON.parse(forge.util.decodeUtf8(decipher.output.getBytes())) as Record<string, unknown>
}

describe('encryptAuthPayload', () => {
  it('使用随机 AES 密钥和 IV，并可由匹配私钥解开', () => {
    const challenge = {
      kid: 'stack-auth-v1',
      publicKeySpki,
      challengeToken: 'challenge-token',
    }
    const payload = { empNo: '2036377', password: 'ValidPass1!' }
    const first = encryptAuthPayload('LOGIN', payload, challenge)
    const second = encryptAuthPayload('LOGIN', payload, challenge)

    expect(first.wrappedKey).not.toBe(second.wrappedKey)
    expect(first.iv).not.toBe(second.iv)
    expect(first.ciphertext).not.toBe(second.ciphertext)
    expect(first.challengeToken).toBe('challenge-token')
    expect(decryptEnvelope(first)).toEqual({
      ...payload,
      challengeToken: 'challenge-token',
      purpose: 'LOGIN',
    })
  })
})
