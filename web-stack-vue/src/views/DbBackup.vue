<template>
  <div class="db-page">
    <header class="db-hero">
      <div>
        <span class="tool-eyebrow">DATABASE TOOLBOX</span>
        <div class="title-row">
          <h1 class="tool-title">数据库备份恢复</h1>
          <el-tooltip content="功能说明">
            <button type="button" class="info-trigger" aria-label="查看数据库备份恢复功能说明" @click="infoOpen = true">
              <el-icon><WarningFilled /></el-icon>
            </button>
          </el-tooltip>
        </div>
        <p class="tool-description">导入不覆盖 · 流式导出 · 密码双层保护</p>
      </div>
      <ConnectionManager
        v-model="managerConnectionId"
        :connections="connections"
        :selector="false"
        @refresh="loadConnections"
      />
    </header>

    <el-empty v-if="!loadingConnections && !connections.length" description="还没有数据库连接，请先新增连接">
      <ConnectionManager
        :connections="connections"
        :selector="false"
        button-text="新增第一个连接"
        @refresh="loadConnections"
      />
    </el-empty>

    <template v-else>
      <div class="backup-grid">
        <ExportPanel :connections="connections" @completed="refreshLogs" />
        <ImportPanel :connections="connections" @completed="refreshLogs" />
      </div>
      <TransferLogTable :key="logVersion" />
    </template>

    <FeatureInfoDialog v-model="infoOpen" kind="backup" />
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { WarningFilled } from '@element-plus/icons-vue'
import type { DbConnection } from '@/types/db'
import { listConnections } from '@/api/dbConnection'
import ConnectionManager from '@/components/db/ConnectionManager.vue'
import FeatureInfoDialog from '@/components/db/FeatureInfoDialog.vue'
import ExportPanel from '@/components/backup/ExportPanel.vue'
import ImportPanel from '@/components/backup/ImportPanel.vue'
import TransferLogTable from '@/components/backup/TransferLogTable.vue'

const connections = ref<DbConnection[]>([])
const managerConnectionId = ref('')
const loadingConnections = ref(true)
const infoOpen = ref(false)
const logVersion = ref(0)

async function loadConnections(): Promise<void> {
  loadingConnections.value = true
  try {
    connections.value = await listConnections()
    if (!connections.value.some((item) => item.id === managerConnectionId.value)) {
      managerConnectionId.value = ''
    }
  } finally {
    loadingConnections.value = false
  }
}

function refreshLogs(): void {
  logVersion.value += 1
}

onMounted(loadConnections)
</script>

<style scoped>
.backup-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
  align-items: start;
  margin-bottom: 16px;
}

@media (max-width: 1099px) {
  .backup-grid {
    grid-template-columns: 1fr;
  }
}
</style>
