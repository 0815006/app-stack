import { describe, expect, it } from 'vitest'
import { decodeKeyText, textToBytes } from './cryptoBytes'

describe('密钥输入格式', () => {
  it('UTF-8、Hex 与 Base64 均解码为原始字节', () => {
    const expected = textToBytes('0123456789abcdef')
    const hex = Buffer.from(expected).toString('hex')
    const base64 = Buffer.from(expected).toString('base64')

    expect(decodeKeyText('0123456789abcdef', 'utf8')).toEqual(expected)
    expect(decodeKeyText(hex, 'hex')).toEqual(expected)
    expect(decodeKeyText(base64, 'base64')).toEqual(expected)
  })
})
