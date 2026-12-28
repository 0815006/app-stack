<template>
  <div class="connection-manager">
    <el-select
      v-if="selector"
      v-model="modelValue"
      class="connection-select"
      placeholder="选择数据库连接"
      filterable
    >
      <el-option v-for="item in connections" :key="item.id" :label="item.alias" :value="item.id">
        <span>{{ item.alias }}</span>
        <span class="option-meta">{{ item.dialect }} · {{ item.host }}:{{ item.port }}</span>
      </el-option>
    </el-select>
    <el-button :icon="Setting" @click="drawerOpen = true">{{ buttonText }}</el-button>

    <el-drawer v-model="drawerOpen" title="数据库连接管理" size="min(760px, 94vw)" append-to-body>
      <div class="manager-toolbar">
        <div>
          <strong>我的连接</strong>
          <p>连接只对当前登录用户可见，删除后别名可重新使用。</p>
        </div>
        <el-button type="primary" :icon="Plus" @click="openCreate">新增连接</el-button>
      </div>
      <el-empty v-if="!connections.length" description="还没有数据库连接">
        <el-button type="primary" @click="openCreate">新增第一个连接</el-button>
      </el-empty>
      <div v-else class="connection-list">
        <article v-for="item in connections" :key="item.id" class="connection-card">
          <div class="connection-main">
            <div class="connection-title">
              <strong>{{ item.alias }}</strong>
              <el-tag size="small" effect="plain">{{ item.dialect }}</el-tag>
            </div>
            <span>{{ item.host }}:{{ item.port }}</span>
            <span>默认库：{{ item.dbName || '未指定' }} · 用户：{{ item.userName }}</span>
          </div>
          <div class="connection-actions">
            <el-button :loading="testingId === item.id" @click="testItem(item)">测试</el-button>
            <el-button @click="openEdit(item)">编辑</el-button>
            <el-button type="danger" plain @click="removeItem(item)">删除</el-button>
          </div>
        </article>
      </div>
    </el-drawer>

    <ConnectionFormDialog
      v-model="formOpen"
      :connection="editing"
      @saved="handleSaved"
    />
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Setting } from '@element-plus/icons-vue'
import type { DbConnection } from '@/types/db'
import { deleteConnection, testConnection } from '@/api/dbConnection'
import ConnectionFormDialog from './ConnectionFormDialog.vue'

withDefaults(defineProps<{
  connections: DbConnection[]
  selector?: boolean
  buttonText?: string
}>(), {
  selector: true,
  buttonText: '管理连接',
})
const modelValue = defineModel<string>({ default: '' })
const emit = defineEmits<{ refresh: []; changed: [] }>()

const drawerOpen = ref(false)
const formOpen = ref(false)
const editing = ref<DbConnection | null>(null)
const testingId = ref('')

function openCreate(): void {
  editing.value = null
  formOpen.value = true
}

function openEdit(item: DbConnection): void {
  editing.value = item
  formOpen.value = true
}

function handleSaved(): void {
  emit('refresh')
  emit('changed')
}

async function testItem(item: DbConnection): Promise<void> {
  testingId.value = item.id
  try {
    const result = await testConnection(item.id)
    result.success ? ElMessage.success(result.message) : ElMessage.error(result.message)
  } finally {
    testingId.value = ''
  }
}

async function removeItem(item: DbConnection): Promise<void> {
  try {
    await ElMessageBox.confirm(`确认删除连接“${item.alias}”？删除后不影响数据库本身。`, '删除连接', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
    await deleteConnection(item.id)
    ElMessage.success('连接已删除')
    emit('refresh')
    emit('changed')
  } catch {
    // 用户取消或接口已给出提示。
  }
}
</script>

<style scoped>
.connection-manager {
  display: flex;
  align-items: center;
  gap: 8px;
}

.connection-select {
  width: min(280px, 45vw);
}

.option-meta {
  float: right;
  margin-left: 18px;
  color: var(--color-muted-foreground);
  font-size: 12px;
}

.manager-toolbar {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 18px;
}

.manager-toolbar strong {
  color: var(--color-primary);
  font-size: 16px;
}

.manager-toolbar p {
  margin: 5px 0 0;
  color: var(--color-muted-foreground);
  font-size: 12px;
}

.connection-list {
  display: grid;
  gap: 12px;
}

.connection-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 16px;
  background: var(--color-background);
  border: 1px solid var(--color-border);
  border-radius: 12px;
}

.connection-main {
  display: grid;
  gap: 5px;
  min-width: 0;
  color: var(--color-muted-foreground);
  font-size: 12px;
}

.connection-title {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--color-primary);
  font-size: 14px;
}

.connection-actions {
  display: flex;
  flex: 0 0 auto;
  gap: 6px;
}

@media (max-width: 720px) {
  .connection-manager,
  .connection-card,
  .manager-toolbar {
    align-items: stretch;
    flex-direction: column;
  }

  .connection-select {
    width: 100%;
  }

  .connection-actions {
    flex-wrap: wrap;
  }
}
</style>
