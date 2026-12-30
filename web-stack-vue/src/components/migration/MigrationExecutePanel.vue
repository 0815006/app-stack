<template>
  <section class="migration-panel">
    <div class="migration-copy">
      <strong>批量执行迁移</strong>
      <p>结构与结构+数据会先删除目标中同名表再重建；仅数据迁移只允许写入空表。</p>
    </div>
    <div class="migration-controls">
      <el-radio-group v-model="mode" :disabled="running">
        <el-radio-button value="STRUCTURE">仅结构</el-radio-button>
        <el-radio-button value="DATA">仅数据</el-radio-button>
        <el-radio-button value="STRUCTURE_AND_DATA">结构 + 数据</el-radio-button>
      </el-radio-group>
      <el-tooltip :disabled="startDisabledReason === ''" :content="startDisabledReason">
        <span>
          <el-button type="primary" :disabled="startDisabledReason !== ''" :loading="prechecking" @click="startPrecheck">
            预检并执行
          </el-button>
        </span>
      </el-tooltip>
    </div>

    <el-alert
      v-if="result"
      type="success"
      :closable="false"
      show-icon
      :title="`迁移完成：${result.tables} 张表，写入 ${result.rows.toLocaleString()} 行`"
      :description="resultDescription"
    />

    <el-dialog
      v-model="confirmOpen"
      :title="requiresDrop ? '确认删除并重建目标表' : '确认迁移数据'"
      width="min(680px, 94vw)"
      append-to-body
      :close-on-click-modal="false"
    >
      <div class="confirm-content">
        <el-alert
          v-if="requiresDrop"
          type="error"
          :closable="false"
          show-icon
          title="已有目标数据会丢失且不可恢复"
          description="预检清单中标记为“删除并重建”的表会被 DROP，然后按源表结构重新创建。"
        />
        <el-alert v-else type="warning" :closable="false" show-icon title="仅写入目标空表，不删除已有表" />

        <el-table v-if="precheck" :data="precheck.items" border size="small">
          <el-table-column prop="table" label="表名" min-width="180" />
          <el-table-column label="预检动作" width="130">
            <template #default="scope">
              <el-tag :type="actionType(scope.row.action)" size="small">{{ actionLabel(scope.row.action) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="message" label="说明" min-width="240" />
        </el-table>

        <el-alert
          v-if="hasBlocked"
          type="error"
          :closable="false"
          show-icon
          title="预检未通过，请调整表选择或目标数据库"
        />

        <div v-if="requiresDrop && !hasBlocked" class="drop-confirm">
          <label>请输入大写 <code>DROP</code> 以确认执行</label>
          <el-input v-model="dropText" placeholder="DROP" autocomplete="off" />
        </div>
      </div>
      <template #footer>
        <el-button @click="confirmOpen = false">取消</el-button>
        <el-button
          type="danger"
          :loading="running"
          :disabled="!canConfirm"
          @click="execute"
        >{{ requiresDrop ? '确认删除并重建' : '确认迁移' }}</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import type { MigrationMode, MigrationResult, PrecheckResponse } from '@/types/db'
import { executeMigration, precheckMigration } from '@/api/dbMigration'

const props = defineProps<{
  sourceConnectionId: string
  sourceDb: string
  targetConnectionId: string
  targetDb: string
  selectedTables: string[]
  crossEngine: boolean
  sameTarget: boolean
}>()
const emit = defineEmits<{ completed: [result: MigrationResult] }>()

const mode = ref<MigrationMode>('STRUCTURE_AND_DATA')
const prechecking = ref(false)
const running = ref(false)
const confirmOpen = ref(false)
const precheck = ref<PrecheckResponse | null>(null)
const dropText = ref('')
const result = ref<MigrationResult | null>(null)
const operationTables = ref<string[]>([])

const requiresDrop = computed(() => mode.value !== 'DATA')
const hasBlocked = computed(() => Boolean(precheck.value?.items.some((item) => item.action === 'BLOCKED')))
const canConfirm = computed(() => Boolean(precheck.value && !hasBlocked.value
  && (!requiresDrop.value || dropText.value === 'DROP')))
const startDisabledReason = computed(() => {
  if (props.crossEngine) return '跨引擎仅支持只读比对，迁移已禁用'
  if (props.sameTarget) return '源库与目标库不能相同'
  if (!props.sourceConnectionId || !props.sourceDb || !props.targetConnectionId || !props.targetDb) return '请先选择源库和目标库'
  if (!props.selectedTables.length) return '请至少选择一张表'
  return ''
})
const resultDescription = computed(() => {
  if (!result.value) return ''
  const dropped = result.value.droppedTables.length ? `删除重建：${result.value.droppedTables.join('、')}` : '未删除目标表'
  return `${dropped} · 耗时 ${result.value.durationMs} ms`
})

async function startPrecheck(): Promise<void> {
  operationTables.value = [...props.selectedTables]
  await runPrecheck()
}

async function startTableAction(table: string, nextMode: MigrationMode): Promise<void> {
  if (prechecking.value || running.value) return
  mode.value = nextMode
  operationTables.value = [table]
  await runPrecheck()
}

async function runPrecheck(): Promise<void> {
  prechecking.value = true
  try {
    precheck.value = await precheckMigration(buildRequest())
    dropText.value = ''
    confirmOpen.value = true
  } finally {
    prechecking.value = false
  }
}

async function execute(): Promise<void> {
  if (!precheck.value) return
  running.value = true
  try {
    const response = await executeMigration({
      ...buildRequest(),
      confirmDrop: requiresDrop.value,
      confirmToken: requiresDrop.value ? precheck.value.confirmToken : undefined,
    })
    result.value = response
    confirmOpen.value = false
    ElMessage.success('迁移执行完成')
    emit('completed', response)
  } finally {
    running.value = false
  }
}

function buildRequest() {
  return {
    sourceConnectionId: props.sourceConnectionId,
    sourceDb: props.sourceDb,
    targetConnectionId: props.targetConnectionId,
    targetDb: props.targetDb,
    tables: operationTables.value,
    mode: mode.value,
  }
}

function actionLabel(action: string): string {
  return ({ DROP_RECREATE: '删除并重建', CREATE: '新建', INSERT_DATA: '写入数据', BLOCKED: '阻止' } as Record<string, string>)[action] || action
}

function actionType(action: string): 'danger' | 'success' | 'warning' | 'info' {
  if (action === 'DROP_RECREATE' || action === 'BLOCKED') return action === 'BLOCKED' ? 'danger' : 'warning'
  if (action === 'CREATE' || action === 'INSERT_DATA') return 'success'
  return 'info'
}

defineExpose({ startTableAction })
</script>

<style scoped>
.migration-panel {
  display: grid;
  gap: 14px;
  padding: 16px;
  background: var(--color-background);
  border: 1px solid var(--color-border);
  border-radius: 12px;
}

.migration-controls {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.migration-copy strong {
  color: var(--color-primary);
}

.migration-copy p {
  margin: 4px 0 0;
  color: var(--color-muted-foreground);
  font-size: 12px;
}

.confirm-content {
  display: grid;
  gap: 14px;
}

.drop-confirm {
  display: grid;
  gap: 8px;
  color: var(--color-secondary);
  font-size: 13px;
}

.drop-confirm code {
  padding: 1px 5px;
  color: var(--color-destructive);
  background: #fee2e2;
  border-radius: 4px;
}

@media (max-width: 820px) {
  .migration-controls {
    align-items: stretch;
    flex-direction: column;
  }
}
</style>
