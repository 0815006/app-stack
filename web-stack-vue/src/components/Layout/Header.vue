<template>
  <div class="header-bar">
    <div class="header-title">斯塔克工具</div>

    <div class="header-right">
      <el-dropdown
        v-if="authStore.status === 'authenticated' && authStore.user"
        trigger="click"
        @command="handleCommand"
      >
        <button type="button" class="account-trigger" :aria-label="`当前用户 ${authStore.user.name}，员工号 ${authStore.user.empNo}`">
          <span class="avatar" aria-hidden="true">{{ authStore.user.name.slice(0, 1) }}</span>
          <span class="account-copy">
            <strong>{{ authStore.user.name }}</strong>
            <small>{{ authStore.user.empNo }}</small>
          </span>
          <el-icon aria-hidden="true"><ArrowDown /></el-icon>
        </button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="password">
              <el-icon aria-hidden="true"><Lock /></el-icon>修改密码
            </el-dropdown-item>
            <el-dropdown-item command="logout" divided>
              <el-icon aria-hidden="true"><SwitchButton /></el-icon>退出登录
            </el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>

      <el-button v-else class="login-trigger" type="primary" plain @click="goToLogin">
        <el-icon aria-hidden="true"><User /></el-icon>
        登录
      </el-button>
    </div>

    <ChangePasswordDialog v-model="passwordDialogVisible" />
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { ArrowDown, Lock, SwitchButton, User } from '@element-plus/icons-vue'
import { useRoute, useRouter } from 'vue-router'
import ChangePasswordDialog from '@/components/auth/ChangePasswordDialog.vue'
import { useAuthStore } from '@/stores/auth'
import { getErrorMessage } from '@/utils/errors'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const passwordDialogVisible = ref(false)

function goToLogin() {
  void router.push({ path: '/login', query: { redirect: route.fullPath } })
}

async function handleCommand(command: string) {
  if (command === 'password') {
    passwordDialogVisible.value = true
    return
  }
  if (command !== 'logout') {
    return
  }
  try {
    await authStore.logout()
    ElMessage.success('已退出登录')
    await router.push('/home')
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '退出失败，请稍后重试'))
  }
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

.account-trigger {
  display: inline-flex;
  align-items: center;
  gap: 9px;
  min-height: 42px;
  padding: 4px 10px 4px 6px;
  color: var(--color-secondary);
  cursor: pointer;
  background: transparent;
  border: 1px solid transparent;
  border-radius: 10px;
  transition: background-color 180ms ease, border-color 180ms ease;
}

.account-trigger:hover,
.account-trigger:focus-visible {
  background: var(--color-background);
  border-color: var(--color-border);
}

.avatar {
  display: grid;
  width: 30px;
  height: 30px;
  color: #fff;
  font-weight: 700;
  background: var(--color-primary);
  border-radius: 8px;
  place-items: center;
}

.account-copy {
  display: flex;
  align-items: flex-start;
  flex-direction: column;
  line-height: 1.2;
}

.account-copy strong {
  max-width: 140px;
  overflow: hidden;
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.account-copy small {
  margin-top: 3px;
  color: var(--color-muted-foreground);
  font-family: Consolas, 'SFMono-Regular', monospace;
  font-size: 11px;
  letter-spacing: 0.04em;
}

.login-trigger {
  min-height: 36px;
}

@media (max-width: 640px) {
  .header-bar { padding: 0 12px; }
  .header-title { font-size: 15px; }
  .account-copy { display: none; }
}
</style>
