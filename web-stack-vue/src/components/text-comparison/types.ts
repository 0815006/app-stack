// 文本比对子组件共享类型

export interface DiffListItem {
  type: 'added' | 'deleted' | 'modified'
  lineIndex: number
  lineDisplay: number | string
  preview: string
}

export interface ChangeLogItem {
  action: string
  lineIndex: number
  lineDisplay: number | string
  detail: string
  timestamp: string
}

