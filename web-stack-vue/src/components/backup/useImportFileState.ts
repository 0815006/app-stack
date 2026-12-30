import { ref } from 'vue'
import type { UploadFile, UploadUserFile } from 'element-plus'
import type { AnalyzeResponse } from '@/types/db'

export function useImportFileState() {
  const fileList = ref<UploadUserFile[]>([])
  const files = ref<File[]>([])
  const analysis = ref<AnalyzeResponse | null>(null)
  const importError = ref('')

  function syncFiles(uploadFiles: UploadUserFile[] = fileList.value): void {
    const selected: File[] = []
    uploadFiles.forEach((item) => {
      if (item.raw) {
        selected.push(item.raw)
      }
    })
    files.value = selected
    analysis.value = null
    importError.value = ''
  }

  function handleFileRemove(_file: UploadFile, uploadFiles: UploadUserFile[]): void {
    syncFiles(uploadFiles)
  }

  return {
    fileList,
    files,
    analysis,
    importError,
    syncFiles,
    handleFileRemove,
  }
}
