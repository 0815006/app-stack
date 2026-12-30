import { bytesToHex } from '@noble/ciphers/utils.js'
import forge from 'node-forge'

export type CipherEncoding = 'base64' | 'hex'
export type KeyEncoding = 'utf8' | CipherEncoding
export type KeyInput = string | Uint8Array

const textEncoder = new TextEncoder()
const textDecoder = new TextDecoder('utf-8', { fatal: true })

export function textToBytes(text: string): Uint8Array {
  return textEncoder.encode(text)
}

export function bytesToText(bytes: Uint8Array): string {
  return textDecoder.decode(bytes)
}

export function keyToBytes(key: KeyInput): Uint8Array {
  return key instanceof Uint8Array ? key : textToBytes(key)
}

export function decodeKeyText(text: string, encoding: KeyEncoding): Uint8Array {
  return encoding === 'utf8' ? textToBytes(text) : decodeCipherBytes(text, encoding)
}

export function concatBytes(...parts: Uint8Array[]): Uint8Array {
  const result = new Uint8Array(parts.reduce((total, part) => total + part.length, 0))
  let offset = 0
  for (const part of parts) {
    result.set(part, offset)
    offset += part.length
  }
  return result
}

export function binaryToBytes(binary: string): Uint8Array {
  const result = new Uint8Array(binary.length)
  for (let index = 0; index < binary.length; index += 1) {
    result[index] = binary.charCodeAt(index)
  }
  return result
}

export function bytesToBinary(bytes: Uint8Array): string {
  let result = ''
  for (const byte of bytes) {
    result += String.fromCharCode(byte)
  }
  return result
}

export function encodeCipherBytes(bytes: Uint8Array, encoding: CipherEncoding): string {
  return encoding === 'hex'
    ? bytesToHex(bytes)
    : forge.util.encode64(bytesToBinary(bytes))
}

export function decodeCipherBytes(text: string, encoding: CipherEncoding): Uint8Array {
  const compact = text.replace(/\s/g, '')
  if (!compact) {
    throw new Error('密文不能为空')
  }

  if (encoding === 'hex') {
    if (compact.length % 2 !== 0 || !/^[0-9a-fA-F]+$/.test(compact)) {
      throw new Error('密文不是有效的 Hex 格式')
    }
    const bytes = new Uint8Array(compact.length / 2)
    for (let index = 0; index < compact.length; index += 2) {
      bytes[index / 2] = Number.parseInt(compact.slice(index, index + 2), 16)
    }
    return bytes
  }

  if (compact.length % 4 === 1 || !/^[A-Za-z0-9+/]*={0,2}$/.test(compact)) {
    throw new Error('密文不是有效的 Base64 格式')
  }
  return binaryToBytes(forge.util.decode64(compact))
}
