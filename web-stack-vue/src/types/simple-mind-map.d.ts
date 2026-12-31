declare module 'simple-mind-map' {
  export interface MindMapNodeData {
    uid?: string
    text?: string
    note?: string
    hyperlink?: string
    tag?: string[]
    generalization?: unknown[]
    expand?: boolean
    [key: string]: unknown
  }

  export interface MindMapNode {
    data: MindMapNodeData
    children?: MindMapNode[]
  }

  export interface MindMapView {
    scale: number
    fit(): void
    reset(): void
    enlarge(): void
    narrow(): void
    setScale(scale: number): void
  }

  export interface MindMapExport {
    export(type: string, download?: boolean, name?: string): Promise<Blob | string | null>
  }

  export interface MindMapOptions {
    el: HTMLElement
    data?: MindMapNode
    layout?: string
    theme?: string
    themeConfig?: Record<string, unknown>
    fit?: boolean
    mousewheelAction?: string
    errorHandler?: (code: unknown, error: unknown) => void
  }

  export interface MindMapPlugin {
    new (options: { mindMap: MindMap }): unknown
    instanceName?: string
  }

  export default class MindMap {
    static usePlugin(plugin: MindMapPlugin): typeof MindMap
    constructor(options: MindMapOptions)
    view: MindMapView
    doExport?: MindMapExport
    getData(): MindMapNode
    execCommand(command: string, ...args: unknown[]): unknown
    on(event: string, handler: (...args: unknown[]) => void): void
    off(event: string, handler: (...args: unknown[]) => void): void
    resize(): void
    destroy(): void
  }
}

declare module 'simple-mind-map/src/parse/xmind.js' {
  interface XmindParser {
    parseXmindFile(
      file: Blob,
      handleMultiCanvas?: (content: unknown[]) => Promise<unknown> | unknown,
    ): Promise<unknown>
    transformToXmind(data: unknown, name: string): Promise<Blob>
  }

  const parser: XmindParser
  export default parser
}

declare module 'simple-mind-map/src/plugins/Export.js' {
  import type { MindMapPlugin } from 'simple-mind-map'
  const plugin: MindMapPlugin
  export default plugin
}

declare module 'simple-mind-map/src/plugins/ExportXMind.js' {
  import type { MindMapPlugin } from 'simple-mind-map'
  const plugin: MindMapPlugin
  export default plugin
}

declare module 'simple-mind-map/src/plugins/ExportPDF.js' {
  import type { MindMapPlugin } from 'simple-mind-map'
  const plugin: MindMapPlugin
  export default plugin
}

declare module 'simple-mind-map/src/plugins/Select.js' {
  import type { MindMapPlugin } from 'simple-mind-map'
  const plugin: MindMapPlugin
  export default plugin
}

declare module 'simple-mind-map/src/plugins/Drag.js' {
  import type { MindMapPlugin } from 'simple-mind-map'
  const plugin: MindMapPlugin
  export default plugin
}

declare module 'simple-mind-map/src/plugins/KeyboardNavigation.js' {
  import type { MindMapPlugin } from 'simple-mind-map'
  const plugin: MindMapPlugin
  export default plugin
}
