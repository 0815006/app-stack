import { createHmac } from 'node:crypto'
import { sm3 } from 'sm-crypto-v2'
import { textToBytes } from './cryptoBytes'
import { describe, expect, it } from 'vitest'
import { calculateExtendedHash } from './hashTool'

describe('扩展摘要算法', () => {
  it('SHA-384 与标准测试向量一致', () => {
    expect(calculateExtendedHash('SHA384', 'abc')).toBe(
      'cb00753f45a35e8bb5a03d699ac65007272c32ab0eded1631a8b605a43ff5bed'
      + '8086072ba1e7cc2358baeca134c825a7',
    )
  })

  it('HMAC-SHA384 与 Node.js 标准实现一致', () => {
    const message = 'The quick brown fox jumps over the lazy dog'
    const expected = createHmac('sha384', 'key').update(message).digest('hex')

    expect(calculateExtendedHash('HMAC-SHA384', message, 'key')).toBe(expected)
  })

  it('SHA3-256、BLAKE3 和 SM3 与标准测试向量一致', () => {
    expect(calculateExtendedHash('SHA3-256', 'abc')).toBe(
      '3a985da74fe225b2045c172d6bd390bd855f086e3e9d525b46bfe24511431532',
    )
    expect(calculateExtendedHash('BLAKE3', 'abc')).toBe(
      '6437b3ac38465133ffb63b75273a8db548c558465d79db03fd359c6cd5bd9d85',
    )
    expect(calculateExtendedHash('SM3', 'abc')).toBe(
      '66c7f0f462eeedd9d1f2d46bdc10e4e24167c4875cf2f7a2297da02b8f4ba8e0',
    )
  })

  it('SHAKE128 与 SHAKE256 按指定字节数输出', () => {
    expect(calculateExtendedHash('SHAKE128', 'abc', '', 32)).toBe(
      '5881092dd818bf5cf8a3ddb793fbcba74097d5c526a6d35f97b83351940f2cc8',
    )
    expect(calculateExtendedHash('SHAKE256', 'abc', '', 32)).toBe(
      '483366601360a8771c6863080cc4114d8db44530f8f1e1ee4f94ea37e78b5739',
    )
    expect(calculateExtendedHash('SHAKE128', 'abc', '', 64)).toHaveLength(128)
  })

  it('HMAC-SHA3-256 与 Node.js 标准实现一致，HMAC-SM3 使用 SM3 密钥模式', () => {
    const message = 'The quick brown fox jumps over the lazy dog'
    const expected = createHmac('sha3-256', 'key').update(message).digest('hex')

    expect(calculateExtendedHash('HMAC-SHA3-256', message, 'key')).toBe(expected)
    expect(calculateExtendedHash('HMAC-SM3', message, 'key')).toBe(
      sm3(message, { key: textToBytes('key'), mode: 'hmac' }),
    )
  })
})
