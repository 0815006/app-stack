import xmindParser from 'simple-mind-map/src/parse/xmind.js'

export interface XmindNodeData {
  uid?: string
  text: string
  note?: string
  hyperlink?: string
  tag?: string[]
  generalization?: unknown[]
  [key: string]: unknown
}

export interface XmindTreeNode {
  data: XmindNodeData
  children: XmindTreeNode[]
}

let uidSequence = 0

/** 解析 XMind 文件为首个画布的节点树。 */
export async function parseXmind(file: Blob): Promise<XmindTreeNode> {
  const parsed = await xmindParser.parseXmindFile(file)
  return normalizeMindMapTree(parsed)
}

/** 将节点树转换为轻量 XMind 压缩包；仅保留文本、备注、链接、标签和概要。 */
export async function exportXmindBlob(data: XmindTreeNode, name: string): Promise<Blob> {
  return xmindParser.transformToXmind(prepareForExport(data), name)
}

/** 将 simple-mind-map 的节点对象收敛为可持久化的稳定结构。 */
export function normalizeMindMapTree(value: unknown): XmindTreeNode {
  if (!isRecord(value)) {
    throw new Error('XMind 节点数据格式不正确')
  }
  const rawData = isRecord(value.data) ? value.data : {}
  const data: XmindNodeData = {
    text: typeof rawData.text === 'string' ? rawData.text : '',
  }
  if (typeof rawData.uid === 'string' && rawData.uid) {
    data.uid = rawData.uid
  }
  if (typeof rawData.note === 'string' && rawData.note) {
    data.note = rawData.note
  }
  if (typeof rawData.hyperlink === 'string' && rawData.hyperlink) {
    data.hyperlink = rawData.hyperlink
  }
  if (Array.isArray(rawData.tag)) {
    data.tag = rawData.tag.filter((item): item is string => typeof item === 'string')
  }
  if (Array.isArray(rawData.generalization)) {
    data.generalization = rawData.generalization
  }
  const children = Array.isArray(value.children)
    ? value.children.map(normalizeMindMapTree)
    : []
  return { data, children }
}

function prepareForExport(node: XmindTreeNode): Record<string, unknown> {
  return {
    data: {
      ...node.data,
      uid: node.data.uid || createUid(),
    },
    children: node.children.map(prepareForExport),
  }
}

function createUid(): string {
  uidSequence += 1
  return `xmind_${Date.now().toString(36)}_${uidSequence.toString(36)}`
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null
}
