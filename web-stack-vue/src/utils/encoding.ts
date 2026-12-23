export const STANDARD_BASE64_ALPHABET = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/'

export function base64Encode(text: string): string {
  const bytes = stringToUtf8Bytes(text)
  let binary = ''
  for (const byte of bytes) {
    binary += String.fromCharCode(byte)
  }
  return btoa(binary)
}

export function base64Decode(text: string): string {
  const binary = atob(text.replace(/\s/g, ''))
  const bytes: number[] = []
  for (let index = 0; index < binary.length; index += 1) {
    bytes.push(binary.charCodeAt(index))
  }
  return utf8BytesToString(bytes)
}

export function translateBase64(
  text: string,
  customAlphabet: string,
  toStandard: boolean,
): string {
  let result = ''
  for (const character of text) {
    if (character === '=') {
      result += '='
      continue
    }

    if (toStandard) {
      const index = customAlphabet.indexOf(character)
      if (index === -1) {
        throw new Error(`输入包含字符表之外的字符：${character}`)
      }
      result += STANDARD_BASE64_ALPHABET.charAt(index)
    } else {
      const index = STANDARD_BASE64_ALPHABET.indexOf(character)
      if (index === -1) {
        throw new Error(`非法的标准 Base64 字符：${character}`)
      }
      result += customAlphabet.charAt(index)
    }
  }
  return result
}

export function unicodeEncode(text: string): string {
  let result = ''
  for (let index = 0; index < text.length; index += 1) {
    const code = text.charCodeAt(index)
    result += code > 127 ? `\\u${code.toString(16).padStart(4, '0')}` : text.charAt(index)
  }
  return result
}

export function unicodeDecode(text: string): string {
  return text.replace(/\\[uU]([0-9a-fA-F]{4})/g, (_match, hex: string) =>
    String.fromCharCode(parseInt(hex, 16)))
}

export function hexEncode(text: string): string {
  return Array.from(stringToUtf8Bytes(text))
    .map((byte) => byte.toString(16).padStart(2, '0'))
    .join('')
}

export function hexDecode(text: string): string {
  const cleaned = text.replace(/\s/g, '')
  if (cleaned.length % 2 !== 0) {
    throw new Error('十六进制字符串长度必须为偶数')
  }
  if (!/^[0-9a-fA-F]+$/.test(cleaned)) {
    throw new Error('输入包含非十六进制字符')
  }

  const bytes: number[] = []
  for (let index = 0; index < cleaned.length; index += 2) {
    bytes.push(parseInt(cleaned.substring(index, index + 2), 16))
  }
  return utf8BytesToString(bytes)
}

function stringToUtf8Bytes(text: string): number[] {
  const bytes: number[] = []
  for (let index = 0; index < text.length; index += 1) {
    const code = text.charCodeAt(index)
    if (code < 0x80) {
      bytes.push(code)
    } else if (code < 0x800) {
      bytes.push(0xc0 | (code >> 6), 0x80 | (code & 0x3f))
    } else if (code < 0xd800 || code >= 0xe000) {
      bytes.push(
        0xe0 | (code >> 12),
        0x80 | ((code >> 6) & 0x3f),
        0x80 | (code & 0x3f),
      )
    } else if (index + 1 < text.length) {
      const next = text.charCodeAt(index + 1)
      const codePoint = 0x10000 + ((code - 0xd800) << 10) + (next - 0xdc00)
      bytes.push(
        0xf0 | (codePoint >> 18),
        0x80 | ((codePoint >> 12) & 0x3f),
        0x80 | ((codePoint >> 6) & 0x3f),
        0x80 | (codePoint & 0x3f),
      )
      index += 1
    }
  }
  return bytes
}

function utf8BytesToString(bytes: number[]): string {
  let result = ''
  let index = 0
  while (index < bytes.length) {
    const first = bytes[index]
    let code: number
    if (first < 0x80) {
      code = first
      index += 1
    } else if ((first & 0xe0) === 0xc0) {
      code = ((first & 0x1f) << 6) | (bytes[index + 1] & 0x3f)
      index += 2
    } else if ((first & 0xf0) === 0xe0) {
      code = ((first & 0x0f) << 12)
        | ((bytes[index + 1] & 0x3f) << 6)
        | (bytes[index + 2] & 0x3f)
      index += 3
    } else if ((first & 0xf8) === 0xf0) {
      code = ((first & 0x07) << 18)
        | ((bytes[index + 1] & 0x3f) << 12)
        | ((bytes[index + 2] & 0x3f) << 6)
        | (bytes[index + 3] & 0x3f)
      index += 4
    } else {
      code = 0xfffd
      index += 1
    }

    if (code <= 0xffff) {
      result += String.fromCharCode(code)
    } else {
      const adjusted = code - 0x10000
      result += String.fromCharCode(0xd800 | (adjusted >> 10))
      result += String.fromCharCode(0xdc00 | (adjusted & 0x3ff))
    }
  }
  return result
}
