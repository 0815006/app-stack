export type KdfAlgorithm =
  | 'PBKDF2-HMAC-SHA256'
  | 'PBKDF2-HMAC-SHA512'
  | 'Argon2id'

export interface KdfSettings {
  algorithm: KdfAlgorithm
  salt: string
  outputBytes: number
  iterations: number
  memoryKiB: number
  parallelism: number
  timeCost: number
  encoding: 'Base64' | 'Hex'
}

export type SignatureAlgorithm = 'RSA-PSS-SHA-256' | 'ECDSA-P-256' | 'Ed25519'

export interface SignatureSettings {
  algorithm: SignatureAlgorithm
  publicKey: string
  privateKey: string
  signatureInput: string
}
