<template>
  <div class="header-bar">
    <div class="header-title">斯塔克工具</div>

    <div class="header-right">
      <form v-if="isEditing" class="emp-form" @submit.prevent="confirmEdit">
        <el-input
          ref="empInputRef"
          v-model="empNoDraft"
          class="emp-input"
          maxlength="7"
          placeholder="输入 7 位工号"
          aria-label="当前操作员工号"
          @blur="confirmEdit"
          @keyup.esc="cancelEdit"
        />
      </form>

      <button
        v-else
        type="button"
        class="emp-trigger"
        :aria-label="triggerLabel"
        @click="startEdit"
      >
        <el-icon :size="16" aria-hidden="true"><User /></el-icon>
        <span>{{ currentEmpNo || '设置工号' }}</span>
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { User } from '@element-plus/icons-vue'
import {
  clearCurrentEmpNo,
  getCurrentEmpNo,
  isEmpNoValid,
  setCurrentEmpNo,
} from '@/utils/currentUser'

const currentEmpNo = ref(getCurrentEmpNo())
const isEditing = ref(false)
const empNoDraft = ref('')
const empInputRef = ref<{ focus: () => void } | null>(null)

const triggerLabel = computed(() => currentEmpNo.value
  ? `切换当前操作员工号，当前为 ${currentEmpNo.value}`
  : '设置当前操作员工号')

function startEdit() {
  empNoDraft.value = currentEmpNo.value
  isEditing.value = true
  nextTick(() => empInputRef.value?.focus())
}

function cancelEdit() {
  isEditing.value = false
}

function confirmEdit() {
  if (!isEditing.value) {
    return
  }

  const trimmed = empNoDraft.value.trim()
  if (trimmed && !isEmpNoValid(trimmed)) {
    ElMessage.warning('工号必须为 7 位数字')
    nextTick(() => empInputRef.value?.focus())
    return
  }

  if (trimmed) {
    setCurrentEmpNo(trimmed)
    currentEmpNo.value = trimmed
    ElMessage.success(`工号已切换为 ${trimmed}`)
  } else {
    clearCurrentEmpNo()
    currentEmpNo.value = ''
    ElMessage.success('已清除当前工号')
  }

  isEditing.value = false
}
</script>

<style scoped>
.header-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  height: 100%;
  padding: 0 20px;
}

.header-title {
  overflow: hidden;
  color: var(--color-primary);
  font-size: 16px;
  font-weight: 700;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.header-right {
  display: flex;
  align-items: center;
  flex: 0 0 auto;
}

.emp-trigger {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  min-height: 36px;
  padding: 0 12px;
  color: var(--color-secondary);
  cursor: pointer;
  background: var(--color-background);
  border: 1px solid var(--color-border);
  border-radius: 8px;
  transition: color 180ms ease, border-color 180ms ease, background-color 180ms ease;
}

.emp-trigger:hover {
  color: var(--color-accent);
  background: #fff;
  border-color: #7dd3fc;
}

.emp-input {
  width: 168px;
}

.emp-form {
  display: flex;
}

@media (max-width: 640px) {
  .header-bar {
    padding: 0 12px;
  }

  .header-title {
    font-size: 15px;
  }

  .emp-trigger {
    padding: 0 9px;
  }
}
</style>
