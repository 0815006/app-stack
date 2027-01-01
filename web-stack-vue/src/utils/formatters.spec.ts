// @vitest-environment jsdom
import { describe, expect, it } from 'vitest'
import {
  formatCssText,
  formatCsvText,
  formatHtmlText,
  formatJsonText,
  formatMarkdownText,
  formatSqlText,
  formatXmlText,
  formatYamlText,
} from './formatters'

describe('formatJsonText', () => {
  it('按 2 空格缩进美化 JSON', () => {
    expect(formatJsonText('{"b":1,"a":[2,3]}'))
      .toBe('{\n  "b": 1,\n  "a": [\n    2,\n    3\n  ]\n}')
  })

  it('支持 4 空格缩进与压缩模式', () => {
    expect(formatJsonText('{"a":{"b":1}}', { indent: 4 }))
      .toBe('{\n    "a": {\n        "b": 1\n    }\n}')
    expect(formatJsonText('{\n  "a": 1\n}', { mode: 'compact' })).toBe('{"a":1}')
  })

  it('按键名递归排序，数组顺序保持不变', () => {
    const input = '{"b":{"d":1,"c":2},"a":[{"z":1,"y":2},3]}'
    expect(formatJsonText(input, { sortKeys: true, mode: 'compact' }))
      .toBe('{"a":[{"y":2,"z":1},3],"b":{"c":2,"d":1}}')
  })

  it('解析失败时抛出可读错误', () => {
    expect(() => formatJsonText('{"a": }')).toThrow(/JSON 解析失败/)
  })
})

describe('formatXmlText', () => {
  it('保留声明、CDATA 与属性中的特殊字符', () => {
    const input = '<?xml version="1.0"?><root><item id="a>b"><![CDATA[<x> & y]]></item><empty/></root>'
    expect(formatXmlText(input)).toBe([
      '<?xml version="1.0"?>',
      '<root>',
      '  <item id="a>b"><![CDATA[<x> & y]]></item>',
      '  <empty/>',
      '</root>',
    ].join('\n'))
  })

  it('支持 4 空格缩进与压缩模式', () => {
    const input = '<root>\n  <item>1</item>\n  <item>2</item>\n</root>'
    expect(formatXmlText(input, { indent: 4 }))
      .toBe('<root>\n    <item>1</item>\n    <item>2</item>\n</root>')
    expect(formatXmlText(input, { mode: 'compact' })).toBe('<root><item>1</item><item>2</item></root>')
  })

  it('非法 XML 抛出错误', () => {
    expect(() => formatXmlText('<root><item></root>')).toThrow(/XML 格式化失败/)
  })
})

describe('formatHtmlText', () => {
  it('格式化片段并保留 script 原始内容', () => {
    const input = '<div class="box"><script>if (a < b) { run() }</script><input disabled></div>'
    expect(formatHtmlText(input)).toBe([
      '<div class="box">',
      '  <script>if (a < b) { run() }</script>',
      '  <input disabled />',
      '</div>',
    ].join('\n'))
  })

  it('保留 template 内容', () => {
    expect(formatHtmlText('<template><div>hi</div></template>')).toBe([
      '<template>',
      '  <div>hi</div>',
      '</template>',
    ].join('\n'))
  })

  it('完整文档不丢失 head 内容', () => {
    const input = '<!DOCTYPE html><html><head><title>t</title></head><body><p>hi</p></body></html>'
    expect(formatHtmlText(input)).toBe([
      '<!DOCTYPE html>',
      '<html>',
      '  <head>',
      '    <title>t</title>',
      '  </head>',
      '  <body>',
      '    <p>hi</p>',
      '  </body>',
      '</html>',
    ].join('\n'))
  })

  it('压缩模式移除注释与多余空白并保留行内间隔', () => {
    const input = '<div>\n  <!-- 注释 -->\n  <span>a</span> <span>b</span>\n</div>'
    expect(formatHtmlText(input, { mode: 'compact' })).toBe('<div><span>a</span> <span>b</span></div>')
  })
})

describe('formatSqlText', () => {
  it('按方言与缩进宽度格式化 SQL', () => {
    expect(formatSqlText('select a from t where id=1')).toBe('SELECT\n  a\nFROM\n  t\nWHERE\n  id = 1')
    expect(formatSqlText('select a from t where id=1', { indent: 4 }))
      .toBe('SELECT\n    a\nFROM\n    t\nWHERE\n    id = 1')
    expect(formatSqlText('select "a"::int from t limit 10', { sqlDialect: 'postgresql' }))
      .toContain('SELECT')
  })
})

describe('formatYamlText', () => {
  it('重新缩进并保留注释', async () => {
    const input = 'a:\n - 1\n - 2\n# note\nb: 2'
    expect(await formatYamlText(input)).toBe('a:\n  - 1\n  - 2\n# note\nb: 2\n')
  })

  it('支持 4 空格缩进', async () => {
    expect(await formatYamlText('a:\n - 1\nb: 2', { indent: 4 })).toBe('a:\n    - 1\nb: 2\n')
  })

  it('非法 YAML 抛出错误', async () => {
    await expect(formatYamlText('a: [1, 2')).rejects.toThrow(/YAML 格式化失败/)
  })
})

describe('formatCssText', () => {
  it('美化 CSS 并支持缩进宽度', async () => {
    expect(await formatCssText('a{color:red;margin:0}')).toBe('a {\n  color: red;\n  margin: 0;\n}\n')
    expect(await formatCssText('a{color:red}', { indent: 4 })).toBe('a {\n    color: red;\n}\n')
  })

  it('支持 SCSS 美化与 CSS 压缩', async () => {
    expect(await formatCssText('$c:red;.a{color:$c;.b{width:1px}}', { cssLanguage: 'scss' }))
      .toBe('$c: red;\n.a {\n  color: $c;\n  .b {\n    width: 1px;\n  }\n}\n')
    expect(await formatCssText('a { color : red ; }', { mode: 'compact' })).toBe('a{color:red}')
  })

  it('SCSS / LESS 不支持压缩时给出提示', async () => {
    await expect(formatCssText('$c: red;', { cssLanguage: 'scss', mode: 'compact' }))
      .rejects.toThrow(/暂不支持压缩/)
  })
})

describe('formatMarkdownText', () => {
  it('规范标题、列表与表格排版', async () => {
    expect(await formatMarkdownText('#   title\n\n-  item')).toBe('# title\n\n- item\n')
  })
})

describe('formatCsvText', () => {
  it('美化模式按列对齐', () => {
    expect(formatCsvText('name,age\nAlice,30\nBob,7'))
      .toBe('name , age\nAlice, 30\nBob  , 7')
  })

  it('压缩模式去除对齐空白并规范引号', () => {
    expect(formatCsvText('a,b\n"x,y","he said ""hi"""', { mode: 'compact' }))
      .toBe('a,b\n"x,y","he said ""hi"""')
  })

  it('补齐列数并保留多行单元格', () => {
    expect(formatCsvText('a,b\n"line1\nline2"', { mode: 'compact' })).toBe('a,b\n"line1\nline2",')
    expect(formatCsvText('a\tb\n1\t2', { csvDelimiter: '\t', mode: 'compact' })).toBe('a\tb\n1\t2')
  })

  it('未闭合引号抛出错误', () => {
    expect(() => formatCsvText('a,"b')).toThrow(/未闭合的引号/)
  })
})
