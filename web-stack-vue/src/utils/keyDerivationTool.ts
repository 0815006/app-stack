import { argon2idAsync } from '@noble/hashes/argon2.js'
import { pbkdf2Async } from '@noble/hashes/pbkdf2.js'
import { sha256, sha512 } from '@noble/hashes/sha2.js'
import { bytesToHex } from '@noble/hashes/utils.js'
import { encodeCipherBytes, textToBytes } from './cryptoBytes'
import type { CipherEncoding } from './cryptoBytes'

export type KeyDerivationAlgorithm =
  | 'PBKDF2-HMAC-SHA256'
  | 'PBKDF2-HMAC-SHA512'
  | 'Argon2id'

export interface KeyDerivationOptions {
  iterations?: number
  memoryKiB?: number
  parallelism?: number
  timeCost?: number
}

function validateOutputBytes(outputBytes: number) {
  if (!Number.isInteger(outputBytes) || outputBytes < 1 || outputBytes > 1024) {
    throw new Error('派生密钥长度必须是 1 到 1024 之间的整数（字节）')
  }
}

/** 使用 PBKDF2 或 Argon2id 从口令和盐派生密钥，默认返回十六进制文本。 */
export async function deriveKey(
  algorithm: KeyDerivationAlgorithm,
  password: string,
  salt: string,
  outputBytes = 32,
  options: KeyDerivationOptions = {},
  encoding: CipherEncoding = 'hex',
): Promise<string> {
  validateOutputBytes(outputBytes)
  if (!password) {
    throw new Error('口令不能为空')
  }
  if (textToBytes(salt).length < 8) {
    throw new Error('盐按 UTF-8 编码后至少需要 8 字节')
  }

  if (algorithm === 'Argon2id') {
    const memoryKiB = options.memoryKiB ?? 65_536
    const timeCost = options.timeCost ?? 3
    const parallelism = options.parallelism ?? 1
    if (!Number.isInteger(memoryKiB) || memoryKiB < 8192 || memoryKiB > 131_072) {
      throw new Error('Argon2id 内存成本必须是 8192 到 131072 KiB 之间的整数')
    }
    if (!Number.isInteger(timeCost) || timeCost < 1 || timeCost > 20) {
      throw new Error('Argon2id 时间成本必须是 1 到 20 之间的整数')
    }
    if (!Number.isInteger(parallelism) || parallelism < 1 || parallelism > 16) {
      throw new Error('Argon2id 并行度必须是 1 到 16 之间的整数')
    }

    const derived = await argon2idAsync(password, salt, {
      dkLen: outputBytes,
      m: memoryKiB,
      p: parallelism,
      t: timeCost,
      maxmem: Math.max(memoryKiB * 2 * 1024, 16 * 1024 * 1024),
      asyncTick: 8,
    })
    return encoding === 'hex' ? bytesToHex(derived) : encodeCipherBytes(derived, encoding)
  }

  const iterations = options.iterations ?? 600_000
  if (!Number.isInteger(iterations) || iterations < 1 || iterations > 10_000_000) {
    throw new Error('PBKDF2 迭代次数必须是 1 到 10000000 之间的整数')
  }
  const hash = algorithm === 'PBKDF2-HMAC-SHA512' ? sha512 : sha256
  const derived = await pbkdf2Async(hash, password, salt, {
    c: iterations,
    dkLen: outputBytes,
    asyncTick: 8,
  })
  return encoding === 'hex' ? bytesToHex(derived) : encodeCipherBytes(derived, encoding)
}
