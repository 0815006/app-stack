import { ed25519 } from '@noble/curves/ed25519.js'
import { p256 } from '@noble/curves/nist.js'
import { sha256 } from '@noble/hashes/sha2.js'
import { bytesToHex, hexToBytes } from '@noble/hashes/utils.js'
import forge from 'node-forge'
import {
  bytesToBinary,
  decodeCipherBytes,
  encodeCipherBytes,
  textToBytes,
} from './cryptoBytes'

export type SignatureAlgorithm = 'RSA-PSS-SHA-256' | 'ECDSA-P-256' | 'Ed25519'

export interface SignatureKeyPair {
  publicKey: string
  privateKey: string
}

function arrayBufferToPem(buffer: ArrayBuffer, label: string): string {
  const bytes = new Uint8Array(buffer)
  const encoded = encodeCipherBytes(bytes, 'base64')
  const lines = encoded.match(/.{1,64}/g) ?? []
  return `-----BEGIN ${label}-----\n${lines.join('\n')}\n-----END ${label}-----`
}

function parseRsaPublicKey(publicKeyPem: string): forge.pki.rsa.PublicKey {
  try {
    return forge.pki.publicKeyFromPem(publicKeyPem.trim())
  } catch {
    throw new Error('公钥无效，请粘贴 PEM 格式的 RSA 公钥')
  }
}

function parseRsaPrivateKey(privateKeyPem: string): forge.pki.rsa.PrivateKey {
  try {
    return forge.pki.privateKeyFromPem(privateKeyPem.trim())
  } catch {
    throw new Error('私钥无效，请粘贴 PEM 格式的 RSA 私钥')
  }
}

function parseHexKey(text: string, expectedBytes: number, label: string): Uint8Array {
  const compact = text.replace(/\s/g, '')
  if (!new RegExp(`^[0-9a-fA-F]{${expectedBytes * 2}}$`).test(compact)) {
    throw new Error(`${label}必须是 ${expectedBytes} 字节 Hex`)
  }
  return hexToBytes(compact)
}

function rsaPssScheme() {
  return forge.pss.create({
    md: forge.md.sha256.create(),
    mgf: forge.mgf.mgf1.create(forge.md.sha256.create()),
    saltLength: 32,
  })
}

async function generateRsaKeyPair(): Promise<SignatureKeyPair> {
  if (globalThis.crypto?.subtle) {
    try {
      const keyPair = await globalThis.crypto.subtle.generateKey(
        {
          name: 'RSA-PSS',
          modulusLength: 2048,
          publicExponent: new Uint8Array([1, 0, 1]),
          hash: 'SHA-256',
        },
        true,
        ['sign', 'verify'],
      ) as CryptoKeyPair
      const publicKey = await globalThis.crypto.subtle.exportKey('spki', keyPair.publicKey)
      const privateKey = await globalThis.crypto.subtle.exportKey('pkcs8', keyPair.privateKey)
      return {
        publicKey: arrayBufferToPem(publicKey, 'PUBLIC KEY'),
        privateKey: arrayBufferToPem(privateKey, 'PRIVATE KEY'),
      }
    } catch {
      // 浏览器策略阻止 Web Crypto 时继续使用纯 JavaScript 实现。
    }
  }

  const keyPair = forge.pki.rsa.generateKeyPair({ bits: 2048, e: 0x10001 })
  return {
    publicKey: forge.pki.publicKeyToPem(keyPair.publicKey),
    privateKey: forge.pki.privateKeyToPem(keyPair.privateKey),
  }
}

/** 为指定签名算法在本机生成密钥对。 */
export async function generateSignatureKeyPair(
  algorithm: SignatureAlgorithm,
): Promise<SignatureKeyPair> {
  if (algorithm === 'RSA-PSS-SHA-256') {
    return generateRsaKeyPair()
  }

  const keyPair = algorithm === 'Ed25519' ? ed25519.keygen() : p256.keygen()
  return {
    publicKey: bytesToHex(keyPair.publicKey),
    privateKey: bytesToHex(keyPair.secretKey),
  }
}

/** 生成 Base64 编码的数字签名。 */
export function signMessage(
  algorithm: SignatureAlgorithm,
  message: string,
  privateKeyText: string,
): string {
  try {
    const data = textToBytes(message)
    if (algorithm === 'RSA-PSS-SHA-256') {
      const privateKey = parseRsaPrivateKey(privateKeyText)
      const digest = forge.md.sha256.create()
      digest.update(forge.util.encodeUtf8(message))
      const signature = privateKey.sign(digest, rsaPssScheme())
      return encodeCipherBytes(
        Uint8Array.from(signature, (character) => character.charCodeAt(0)),
        'base64',
      )
    }

    if (algorithm === 'Ed25519') {
      const privateKey = parseHexKey(privateKeyText, 32, 'Ed25519 私钥')
      return encodeCipherBytes(ed25519.sign(data, privateKey), 'base64')
    }

    const privateKey = parseHexKey(privateKeyText, 32, 'P-256 私钥')
    const signature = p256.sign(sha256(data), privateKey, {
      prehash: false,
      lowS: true,
      format: 'compact',
    }).toBytes('compact')
    return encodeCipherBytes(signature, 'base64')
  } catch (error) {
    if (error instanceof Error && error.message.includes('私钥')) {
      throw error
    }
    throw new Error('签名生成失败，请检查私钥和消息内容')
  }
}

/** 验证 Base64 编码的数字签名。 */
export function verifySignature(
  algorithm: SignatureAlgorithm,
  message: string,
  signatureText: string,
  publicKeyText: string,
): boolean {
  let signature: Uint8Array
  try {
    signature = decodeCipherBytes(signatureText, 'base64')
  } catch (error) {
    const detail = error instanceof Error && error.message.includes('为空')
      ? '签名不能为空'
      : '签名不是有效的 Base64 格式'
    throw new Error(detail)
  }

  const data = textToBytes(message)
  if (algorithm === 'RSA-PSS-SHA-256') {
    const publicKey = parseRsaPublicKey(publicKeyText)
    try {
      const digest = forge.md.sha256.create()
      digest.update(forge.util.encodeUtf8(message))
      return publicKey.verify(
        digest.digest().bytes(),
        bytesToBinary(signature),
        rsaPssScheme(),
      )
    } catch {
      return false
    }
  }

  if (algorithm === 'Ed25519') {
    const publicKey = parseHexKey(publicKeyText, 32, 'Ed25519 公钥')
    try {
      return ed25519.verify(signature, data, publicKey, { zip215: false })
    } catch {
      return false
    }
  }

  const publicKey = parseHexKey(publicKeyText, 33, 'P-256 公钥')
  try {
    return p256.verify(signature, sha256(data), publicKey, {
      prehash: false,
      lowS: true,
      format: 'compact',
    })
  } catch {
    return false
  }
}
