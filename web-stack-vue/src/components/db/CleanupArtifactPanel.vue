<template>
  <section class="cleanup-panel">
    <div class="cleanup-toolbar">
      <div>
        <strong>失败残留对象</strong>
        <p>仅显示当前登录用户由 Stack 任务创建且仍为 ORPHAN 的对象。</p>
      </div>
      <div class="cleanup-controls">
        <el-select v-model="connectionId" class="cleanup-select" placeholder="选择目标连接" @change="load">
          <el-option v-for="item in connections" :key="item.id" :label="item.alias" :value="item.id" />
        </el-select>
        <el-button :icon="Refresh" :loading="loading" :disabled="!connectionId" @click="load">刷新检查</el-button>
      </div>
    </div>

    <el-empty v-if="!connectionId" description="选择连接后检查残留对象" :image-size="72" />
    <el-table v-else v-loading="loading" :data="artifacts" empty-text="当前连接没有失败残留对象">
      <el-table-column prop="dbName" label="数据库" min-width="130" />
      <el-table-column prop="tableName" label="表名" min-width="180" />
      <el-table-column prop="taskType" label="来源" width="110" />
      <el-table-column prop="createTime" label="创建时间" min-width="170" />
      <el-table-column label="实时检查" width="120">
        <template #default="scope">
          <el-tag :type="scope.row.existsInTarget ? 'warning' : 'info'" size="small">
            {{ scope.row.existsInTarget ? '表仍存在' : '表已不存在' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="120" align="right">
        <template #default="scope">
          <el-button
            v-if="scope.row.existsInTarget"
            type="danger"
            plain
            size="small"
            @click="openConfirm(scope.row)"
          >清理</el-button>
          <el-button v-else link type="primary" @click="markGone(scope.row)">标记清理</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="confirmOpen" title="清理失败残留表" width="min(560px, 92vw)" append-to-body>
      <div v-if="current" class="confirm-content">
        <el-alert
          type="error"
          :closable="false"
          show-icon
          title="仅删除 Stack 任务创建的残留表，此操作不可恢复"
        />
        <dl>
          <div><dt>连接</dt><dd>{{ connectionAlias }}</dd></div>
          <div><dt>数据库</dt><dd>{{ current.dbName }}</dd></div>
          <div><dt>表名</dt><dd><code>{{ current.tableName }}</code></dd></div>
          <div><dt>来源任务</dt><dd>{{ current.taskType }} / {{ current.taskId }}</dd></div>
        </dl>
        <label>请输入完全一致的表名以确认</label>
        <el-input v-model="confirmName" :placeholder="current.tableName" autocomplete="off" />
      </div>
      <template #footer>
        <el-button @click="confirmOpen = false">取消</el-button>
        <el-button
          type="danger"
          :disabled="!current || confirmName !== current.tableName"
          :loading="cleaning"
          @click="confirmDrop"
        >确认删除残留表</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import type { CleanupArtifact, DbConnection } from '@/types/db'
import { cleanupArtifact, getCleanupArtifacts } from '@/api/dbMigration'

const props = defineProps<{ connections: DbConnection[] }>()
const emit = defineEmits<{ cleaned: [] }>()

const connectionId = ref('')
const artifacts = ref<CleanupArtifact[]>([])
const loading = ref(false)
const cleaning = ref(false)
const confirmOpen = ref(false)
const current = ref<CleanupArtifact | null>(null)
const confirmName = ref('')
const connectionAlias = computed(() => props.connections.find((item) => item.id === connectionId.value)?.alias || '-')

watch(() => props.connections, (items) => {
  if (!items.some((item) => item.id === connectionId.value)) {
    connectionId.value = items[0]?.id || ''
    void load()
  }
}, { immediate: true })

async function load(): Promise<void> {
  if (!connectionId.value) {
    artifacts.value = []
    return
  }
  loading.value = true
  try {
    artifacts.value = await getCleanupArtifacts(connectionId.value)
  } finally {
    loading.value = false
  }
}

function openConfirm(item: CleanupArtifact): void {
  current.value = item
  confirmName.value = ''
  confirmOpen.value = true
}

async function confirmDrop(): Promise<void> {
  if (!current.value) return
  cleaning.value = true
  try {
    const result = await cleanupArtifact(current.value.id, confirmName.value)
    ElMessage.success(result.message)
    confirmOpen.value = false
    await load()
    emit('cleaned')
  } finally {
    cleaning.value = false
  }
}

async function markGone(item: CleanupArtifact): Promise<void> {
  try {
    await ElMessageBox.confirm(`目标库中已不存在表 ${item.tableName}，确认仅标记该记录为已清理？`, '标记清理', {
      type: 'info',
      confirmButtonText: '标记清理',
      cancelButtonText: '取消',
    })
    const result = await cleanupArtifact(item.id, item.tableName)
    ElMessage.success(result.message)
    await load()
    emit('cleaned')
  } catch {
    // 用户取消或接口已提示错误。
  }
}
</script>

<style scoped>
.cleanup-panel {
  padding-top: 8px;
}

.cleanup-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
}

.cleanup-toolbar strong {
  color: var(--color-primary);
}

.cleanup-toolbar p {
  margin: 4px 0 0;
  color: var(--color-muted-foreground);
  font-size: 12px;
}

.cleanup-controls {
  display: flex;
  gap: 8px;
}

.cleanup-select {
  width: 220px;
}

.confirm-content {
  display: grid;
  gap: 14px;
}

.confirm-content dl {
  display: grid;
  gap: 8px;
  margin: 0;
  padding: 12px;
  background: var(--color-background);
  border-radius: 8px;
}

.confirm-content dl div {
  display: grid;
  grid-template-columns: 80px 1fr;
}

.confirm-content dt {
  color: var(--color-muted-foreground);
}

.confirm-content dd {
  margin: 0;
  overflow-wrap: anywhere;
}

.confirm-content label {
  color: var(--color-secondary);
  font-size: 13px;
}

@media (max-width: 720px) {
  .cleanup-toolbar,
  .cleanup-controls {
    align-items: stretch;
    flex-direction: column;
  }

  .cleanup-select {
    width: 100%;
  }
}
</style>
