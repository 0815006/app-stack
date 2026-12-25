import forge from 'node-forge'

export type AuthPurpose = 'LOGIN' | 'REGISTER' | 'CHANGE_PASSWORD'

export interface AuthEncryptionContext {
  kid: string
  publicKeySpki: string
  challengeToken: string
}

export interface TransitEnvelope {
  kid: string
  challengeToken: string
  wrappedKey: string
  iv: string
  ciphertext: string
}

/**
 * 使用固定 RSA 公钥包裹一次性 AES 密钥，并以 AES-256-GCM 加密认证载荷。
 */
export function encryptAuthPayload(
  purpose: AuthPurpose,
  payload: object,
  context: AuthEncryptionContext,
): TransitEnvelope {
  const publicDer = forge.util.decode64(context.publicKeySpki)
  const publicKey = forge.pki.publicKeyFromAsn1(forge.asn1.fromDer(publicDer))
  const aesKey = forge.random.getBytesSync(32)
  const iv = forge.random.getBytesSync(12)
  const plaintext = forge.util.encodeUtf8(JSON.stringify({
    ...payload,
    challengeToken: context.challengeToken,
    purpose,
  }))

  const cipher = forge.cipher.createCipher('AES-GCM', aesKey)
  cipher.start({ iv, tagLength: 128 })
  cipher.update(forge.util.createBuffer(plaintext))
  if (!cipher.finish()) {
    throw new Error('认证数据加密失败')
  }

  const wrappedKey = publicKey.encrypt(aesKey, 'RSA-OAEP', {
    md: forge.md.sha256.create(),
    mgf1: { md: forge.md.sha256.create() },
  })
  const ciphertext = cipher.output.getBytes() + cipher.mode.tag.getBytes()

  return {
    kid: context.kid,
    challengeToken: context.challengeToken,
    wrappedKey: forge.util.encode64(wrappedKey),
    iv: forge.util.encode64(iv),
    ciphertext: forge.util.encode64(ciphertext),
  }
}
