import type { UploadFile } from 'element-plus'
import { describe, expect, it } from 'vitest'
import { useImportFileState } from './useImportFileState'

describe('useImportFileState', () => {
  it('删除文件时使用上传组件返回的最新文件列表', () => {
    const state = useImportFileState()
    const raw = new File(['SELECT 1;'], 'stack.sql', { type: 'application/sql' })
    const removed = {
      name: 'stack.sql',
      status: 'ready',
      uid: 1,
      raw,
    } as UploadFile
    state.fileList.value = [removed]
    state.files.value = [raw]
    state.analysis.value = { files: [], totalBytes: 9, totalInserts: 0, totalRows: 0 }

    state.handleFileRemove(removed, [])

    expect(state.files.value).toEqual([])
    expect(state.analysis.value).toBeNull()
  })
})
