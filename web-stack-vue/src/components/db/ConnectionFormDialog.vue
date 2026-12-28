<template>
  <el-dialog
    v-model="visible"
    :title="connection ? '编辑数据库连接' : '新增数据库连接'"
    width="min(680px, 94vw)"
    append-to-body
    destroy-on-close
  >
    <el-form label-position="top" @submit.prevent="save">
      <div class="form-section">
        <h3>基本信息</h3>
        <div class="form-grid">
          <el-form-item label="连接别名" required>
            <el-input v-model="form.alias" maxlength="64" placeholder="例如：生产只读库" autocomplete="off" />
          </el-form-item>
          <el-form-item label="数据库引擎" required>
            <el-select v-model="form.dialect" class="full-width" @change="handleDialectChange">
              <el-option v-for="item in dialects" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
          </el-form-item>
        </div>
      </div>

      <div class="form-section">
        <h3>连接地址</h3>
        <div class="form-grid form-grid--address">
          <el-form-item label="主机" required>
            <el-input v-model="form.host" placeholder="127.0.0.1" autocomplete="off" />
          </el-form-item>
          <el-form-item label="端口" required>
            <el-input-number v-model="form.port" :min="1" :max="65535" controls-position="right" class="full-width" />
          </el-form-item>
          <el-form-item label="默认数据库">
            <el-input v-model="form.dbName" placeholder="可选" autocomplete="off" />
          </el-form-item>
        </div>
      </div>

      <div class="form-section">
        <h3>登录凭据</h3>
        <div class="form-grid">
          <el-form-item label="用户名" required>
            <el-input v-model="form.userName" autocomplete="off" />
          </el-form-item>
          <el-form-item label="密码" :required="!connection">
            <el-input
              v-model="form.password"
              type="password"
              show-password
              autocomplete="new-password"
              :placeholder="connection ? '留空则保留原密码' : '请输入连接密码'"
            />
          </el-form-item>
        </div>
        <p class="form-hint">密码在浏览器内使用 RSA-OAEP 加密后传输，后端使用 AES-256-GCM 加密保存。</p>
      </div>

      <el-alert
        v-if="testResult"
        :title="testResult.message"
        :type="testResult.success ? 'success' : 'error'"
        :closable="false"
        show-icon
      />
    </el-form>
    <template #footer>
      <div class="dialog-footer">
        <el-button :loading="testing" @click="testConnection">测试连接</el-button>
        <span class="footer-spacer" />
        <el-button @click="visible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存连接</el-button>
      </div>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { DbConnection, DbConnectionInput, DbDialect, DbTestResult } from '@/types/db'
import { createConnection, testConnection as testExisting, testUnsavedConnection, updateConnection } from '@/api/dbConnection'

const props = defineProps<{
  modelValue: boolean
  connection: DbConnection | null
}>()
const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  saved: []
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value),
})
const saving = ref(false)
const testing = ref(false)
const testResult = ref<DbTestResult | null>(null)
const dialects: Array<{ value: DbDialect; label: string; port: number }> = [
  { value: 'MYSQL', label: 'MySQL', port: 3306 },
  { value: 'TDSQL', label: 'TDSQL', port: 3306 },
  { value: 'POSTGRESQL', label: 'PostgreSQL', port: 5432 },
  { value: 'GAUSSDB', label: 'GaussDB / openGauss', port: 8000 },
]
const form = reactive<DbConnectionInput>({
  alias: '', dialect: 'MYSQL', host: '127.0.0.1', port: 3306, dbName: '', userName: '', password: '',
})

watch(() => props.modelValue, (open) => {
  if (!open) {
    return
  }
  const source = props.connection
  Object.assign(form, source ? {
    alias: source.alias,
    dialect: source.dialect,
    host: source.host,
    port: source.port,
    dbName: source.dbName || '',
    userName: source.userName,
    password: '',
  } : {
    alias: '', dialect: 'MYSQL', host: '127.0.0.1', port: 3306, dbName: '', userName: '', password: '',
  })
  testResult.value = null
})

function handleDialectChange(value: DbDialect): void {
  form.port = dialects.find((item) => item.value === value)?.port || form.port
}

async function testConnection(): Promise<void> {
  testing.value = true
  testResult.value = null
  try {
    testResult.value = props.connection && !form.password
      ? await testExisting(props.connection.id)
      : await testUnsavedConnection({ ...form })
  } finally {
    testing.value = false
  }
}

async function save(): Promise<void> {
  saving.value = true
  try {
    if (props.connection) {
      await updateConnection(props.connection.id, { ...form })
    } else {
      await createConnection({ ...form })
    }
    ElMessage.success('连接已保存')
    visible.value = false
    emit('saved')
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.form-section + .form-section {
  margin-top: 18px;
}

.form-section h3 {
  margin: 0 0 12px;
  color: var(--color-primary);
  font-size: 14px;
}

.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 14px;
}

.form-grid--address {
  grid-template-columns: minmax(0, 1.5fr) minmax(120px, 0.7fr) minmax(0, 1fr);
}

.full-width {
  width: 100%;
}

.form-hint {
  margin: -4px 0 14px;
  color: var(--color-muted-foreground);
  font-size: 12px;
}

.dialog-footer {
  display: flex;
  align-items: center;
  gap: 8px;
}

.footer-spacer {
  flex: 1;
}

@media (max-width: 640px) {
  .form-grid,
  .form-grid--address {
    grid-template-columns: 1fr;
  }
}
</style>
