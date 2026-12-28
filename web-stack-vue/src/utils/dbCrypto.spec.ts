import forge from 'node-forge'
import { beforeAll, beforeEach, describe, expect, it, vi } from 'vitest'

const { get, post } = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn() }))

vi.mock('@/utils/request', () => ({
  http: { get, post },
}))

import { encryptDbPassword } from './dbCrypto'

let keyPair: forge.pki.rsa.KeyPair
let publicKeySpki: string

beforeAll(() => {
  keyPair = forge.pki.rsa.generateKeyPair({ bits: 1024, e: 0x10001 })
  publicKeySpki = forge.util.encode64(
    forge.asn1.toDer(forge.pki.publicKeyToAsn1(keyPair.publicKey)).getBytes(),
  )
}, 30_000)

beforeEach(() => {
  get.mockReset()
  post.mockReset()
  get.mockImplementation((url: string) => {
    if (url === '/auth/csrf') {
      return Promise.resolve({ headerName: 'X-XSRF-TOKEN', token: 'csrf' })
    }
    return Promise.resolve({ kid: 'stack-db-v1', algorithm: 'RSA-OAEP-SHA-256', publicKeySpki })
  })
  post.mockResolvedValue({ challengeToken: 'db-challenge', expiresAt: '2099-01-01T00:00:00' })
})

describe('encryptDbPassword', () => {
  it('使用 RSA-OAEP 直接加密密码并绑定数据库凭据用途', async () => {
    const encrypted = await encryptDbPassword('ValidPass1!', 'CREATE_CONNECTION')
    const plain = keyPair.privateKey.decrypt(forge.util.decode64(encrypted.passwordCipher), 'RSA-OAEP', {
      md: forge.md.sha256.create(),
      mgf1: { md: forge.md.sha256.create() },
    })

    expect(forge.util.decodeUtf8(plain)).toBe('ValidPass1!')
    expect(encrypted.challengeToken).toBe('db-challenge')
    expect(post).toHaveBeenCalledWith('/db/secret/challenge', { purpose: 'CREATE_CONNECTION' })
  })
})
