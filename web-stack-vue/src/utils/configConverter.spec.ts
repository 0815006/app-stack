// @vitest-environment jsdom
import { describe, expect, it } from 'vitest'
import { convertConfigText } from './configConverter'

describe('XML 转 JSON', () => {
  it('转换属性、嵌套元素、重复节点与空元素', () => {
    const input = '<app version="1.0"><server><port>8080</port></server><item>a</item><item>b</item><empty/></app>'
    const result = JSON.parse(convertConfigText(input, { direction: 'xml-to-json' }))

    expect(result).toEqual({
      app: {
        '@version': '1.0',
        server: { port: '8080' },
        item: ['a', 'b'],
        empty: '',
      },
    })
  })

  it('属性与文本并存时使用 #text', () => {
    const result = JSON.parse(convertConfigText(
      '<price currency="USD">10</price>',
      { direction: 'xml-to-json' },
    ))

    expect(result).toEqual({ price: { '@currency': 'USD', '#text': '10' } })
  })

  it('可推断数字和布尔值，同时保留前导零字符串', () => {
    const input = '<config><port>8080</port><ratio>1.5</ratio><enabled>true</enabled><code>001</code></config>'
    const result = JSON.parse(convertConfigText(input, {
      direction: 'xml-to-json',
      inferTypes: true,
    }))

    expect(result.config).toEqual({
      port: 8080,
      ratio: 1.5,
      enabled: true,
      code: '001',
    })
  })

  it('拒绝 DOCTYPE、非法 XML 与混合内容', () => {
    expect(() => convertConfigText('<!DOCTYPE root><root/>', { direction: 'xml-to-json' }))
      .toThrow(/DOCTYPE/)
    expect(() => convertConfigText('<root><item></root>', { direction: 'xml-to-json' }))
      .toThrow(/XML 解析失败/)
    expect(() => convertConfigText('<root>前<item>后</item></root>', { direction: 'xml-to-json' }))
      .toThrow(/混合内容/)
  })
})

describe('JSON 转 XML', () => {
  it('转换属性、数组与空值，并为多个顶层字段补充根元素', () => {
    const input = JSON.stringify({
      '@version': '1.0',
      name: 'demo',
      items: ['a', 'b'],
      empty: null,
    })

    expect(convertConfigText(input, { direction: 'json-to-xml', rootName: 'config' })).toBe([
      '<?xml version="1.0" encoding="UTF-8"?>',
      '<config version="1.0">',
      '  <name>demo</name>',
      '  <items>a</items>',
      '  <items>b</items>',
      '  <empty/>',
      '</config>',
    ].join('\n'))
  })

  it('只有一个顶层字段时使用该字段作为根元素', () => {
    const input = '{"app":{"server":{"port":8080}}}'

    expect(convertConfigText(input, { direction: 'json-to-xml', indent: 4 })).toBe([
      '<?xml version="1.0" encoding="UTF-8"?>',
      '<app>',
      '    <server>',
      '        <port>8080</port>',
      '    </server>',
      '</app>',
    ].join('\n'))
  })

  it('支持属性和 #text 内联输出并转义特殊字符', () => {
    const input = '{"price":{"@currency":"USD","#text":"10 < 20 & ok"}}'

    expect(convertConfigText(input, { direction: 'json-to-xml' })).toBe([
      '<?xml version="1.0" encoding="UTF-8"?>',
      '<price currency="USD">10 &lt; 20 &amp; ok</price>',
    ].join('\n'))
  })

  it('拒绝非法 JSON、非对象顶层、非法元素名和混合内容', () => {
    expect(() => convertConfigText('{"a":}', { direction: 'json-to-xml' }))
      .toThrow(/JSON 解析失败/)
    expect(() => convertConfigText('["a"]', { direction: 'json-to-xml' }))
      .toThrow(/顶层必须是对象/)
    expect(() => convertConfigText('{"1bad":1}', { direction: 'json-to-xml' }))
      .toThrow(/合法的 XML 名称/)
    expect(() => convertConfigText('{"root":{"#text":"前","item":"后"}}', { direction: 'json-to-xml' }))
      .toThrow(/混合内容/)
  })
})
