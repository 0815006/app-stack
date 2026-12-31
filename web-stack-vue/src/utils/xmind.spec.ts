import { Buffer } from 'node:buffer'
import { afterAll, beforeAll, describe, expect, it, vi } from 'vitest'
import type { XmindTreeNode } from './xmind'

interface ReaderEvent {
  target: { result: string | ArrayBuffer }
}

class TestFileReader {
  result: string | ArrayBuffer | null = null
  onload: ((event: ReaderEvent) => void) | null = null
  onerror: ((error: unknown) => void) | null = null

  readAsArrayBuffer(blob: Blob): void {
    void blob.arrayBuffer().then((result) => this.finish(result))
  }

  readAsDataURL(blob: Blob): void {
    void blob.arrayBuffer().then((buffer) => {
      const base64 = Buffer.from(buffer).toString('base64')
      this.finish(`data:${blob.type || 'application/octet-stream'};base64,${base64}`)
    })
  }

  private finish(result: string | ArrayBuffer): void {
    this.result = result
    this.onload?.({ target: { result } })
  }
}

let exportXmindBlob: typeof import('./xmind').exportXmindBlob
let parseXmind: typeof import('./xmind').parseXmind

beforeAll(async () => {
  let html = ''
  const textElement = {
    get innerHTML(): string {
      return html
    },
    set innerHTML(value: string) {
      html = value
      this.textContent = value.replace(/<[^>]*>/g, '')
    },
    textContent: '',
  }
  vi.stubGlobal('document', {
    documentElement: {},
    createElement: () => textElement,
  })
  vi.stubGlobal('FileReader', TestFileReader)
  const xmind = await import('./xmind')
  exportXmindBlob = xmind.exportXmindBlob
  parseXmind = xmind.parseXmind
})

afterAll(() => {
  vi.unstubAllGlobals()
})

describe('xmind 轻量解析导出', () => {
  it('应保留节点文本、备注、链接、标签与子节点', async () => {
    const source: XmindTreeNode = {
      data: { text: '项目计划' },
      children: [
        {
          data: {
            text: '第一阶段',
            note: '交付说明',
            hyperlink: 'https://example.com',
            tag: ['高优先级'],
          },
          children: [{ data: { text: '任务 A' }, children: [] }],
        },
      ],
    }

    const blob = await exportXmindBlob(source, '项目计划')
    const parsed = await parseXmind(blob)

    expect(parsed.data.text).toBe('项目计划')
    expect(parsed.children[0].data).toMatchObject({
      text: '第一阶段',
      note: '交付说明',
      hyperlink: 'https://example.com',
      tag: ['高优先级'],
    })
    expect(parsed.children[0].children[0].data.text).toBe('任务 A')
  })

  it('应拒绝不是 XMind 压缩包的输入', async () => {
    await expect(parseXmind(new Blob(['invalid']))).rejects.toThrow()
  })
})
