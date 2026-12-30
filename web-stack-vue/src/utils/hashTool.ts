import { blake3 } from '@noble/hashes/blake3.js'
import { hmac } from '@noble/hashes/hmac.js'
import { sha384 } from '@noble/hashes/sha2.js'
import { sha3_256, shake128, shake256 } from '@noble/hashes/sha3.js'
import { bytesToHex, utf8ToBytes } from '@noble/hashes/utils.js'
import { sm3 } from 'sm-crypto-v2'
import { keyToBytes } from './cryptoBytes'
import type { KeyInput } from './cryptoBytes'

export type ExtendedHashAlgorithm =
  | 'SHA384'
  | 'HMAC-SHA384'
  | 'SHA3-256'
  | 'SHAKE128'
  | 'SHAKE256'
  | 'HMAC-SHA3-256'
  | 'BLAKE3'
  | 'SM3'
  | 'HMAC-SM3'

export function calculateExtendedHash(
  algorithm: ExtendedHashAlgorithm,
  input: string,
  key: KeyInput = '',
  outputBytes = 32,
): string {
  const data = utf8ToBytes(input)

  if ((algorithm === 'SHAKE128' || algorithm === 'SHAKE256')
    && (!Number.isInteger(outputBytes) || outputBytes < 1 || outputBytes > 1024)) {
    throw new Error('SHAKE 输出长度必须是 1 到 1024 之间的整数（字节）')
  }

  switch (algorithm) {
    case 'SHA384':
      return bytesToHex(sha384(data))
    case 'HMAC-SHA384':
      return bytesToHex(hmac(sha384, keyToBytes(key), data))
    case 'SHA3-256':
      return bytesToHex(sha3_256(data))
    case 'SHAKE128':
      return bytesToHex(shake128(data, { dkLen: outputBytes }))
    case 'SHAKE256':
      return bytesToHex(shake256(data, { dkLen: outputBytes }))
    case 'HMAC-SHA3-256':
      return bytesToHex(hmac(sha3_256, keyToBytes(key), data))
    case 'BLAKE3':
      return bytesToHex(blake3(data))
    case 'SM3':
      return sm3(input)
    case 'HMAC-SM3':
      return sm3(input, { key: keyToBytes(key), mode: 'hmac' })
  }
}
