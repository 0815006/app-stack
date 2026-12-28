import forge from 'node-forge'
import { http } from '@/utils/request'
import type { DbSecretPurpose } from '@/types/db'

interface TransitKeyResponse {
  kid: string
  algorithm: string
  publicKeySpki: string
}

interface ChallengeResponse {
  challengeToken: string
  expiresAt: string
}

interface CsrfResponse {
  headerName: string
  token: string
}

async function ensureCsrf(): Promise<void> {
  await http.get<CsrfResponse>('/auth/csrf', { silent: true })
}

export async function encryptDbPassword(
  password: string,
  purpose: DbSecretPurpose,
): Promise<{ passwordCipher: string; challengeToken: string }> {
  await ensureCsrf()
  const [key, challenge] = await Promise.all([
    http.get<TransitKeyResponse>('/db/secret/transit-key'),
    http.post<ChallengeResponse>('/db/secret/challenge', { purpose }),
  ])
  const publicDer = forge.util.decode64(key.publicKeySpki)
  const publicKey = forge.pki.publicKeyFromAsn1(forge.asn1.fromDer(publicDer))
  const encrypted = publicKey.encrypt(forge.util.encodeUtf8(password), 'RSA-OAEP', {
    md: forge.md.sha256.create(),
    mgf1: { md: forge.md.sha256.create() },
  })
  return {
    passwordCipher: forge.util.encode64(encrypted),
    challengeToken: challenge.challengeToken,
  }
}

export function resetDbCsrfState(): void {
  // 保留导出以兼容调用方；当前实现每次签发挑战值前都会刷新 CSRF 令牌。
}
