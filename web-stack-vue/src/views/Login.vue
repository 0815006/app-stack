<template>
  <main class="auth-page">
    <section class="auth-panel" aria-labelledby="login-title">
      <div class="auth-brand">
        <img src="/stack-logo.svg" alt="" width="44" height="44" />
        <div>
          <span class="eyebrow">STACK ACCESS</span>
          <strong>斯塔克工具</strong>
        </div>
      </div>

      <div class="auth-heading">
        <h1 id="login-title">登录工具账户</h1>
        <p>访客可以继续使用公开工具；登录后会话仅保存在服务端。</p>
      </div>

      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent>
        <el-form-item label="员工号" prop="empNo">
          <el-input
            v-model="form.empNo"
            maxlength="7"
            inputmode="numeric"
            autocomplete="username"
            placeholder="请输入 7 位员工号"
            aria-label="7 位员工号"
          />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            autocomplete="current-password"
            placeholder="请输入密码"
            aria-label="登录密码"
            @keyup.enter="submit"
          />
        </el-form-item>

        <p v-if="submitError" class="form-error" role="alert">{{ submitError }}</p>

        <el-button
          class="submit-button"
          type="primary"
          native-type="submit"
          :loading="submitting"
          :disabled="submitting"
          @click="submit"
        >
          登录
        </el-button>
      </el-form>

      <div class="auth-footer">
        <router-link :to="registerTarget">还没有账户？注册</router-link>
        <router-link to="/home">以访客身份返回首页</router-link>
      </div>
    </section>
  </main>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import type { FormInstance, FormRules } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { getErrorMessage } from '@/utils/errors'

interface LoginForm {
  empNo: string
  password: string
}

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const formRef = ref<FormInstance>()
const submitting = ref(false)
const submitError = ref('')
const form = reactive<LoginForm>({ empNo: '', password: '' })
const rules: FormRules<LoginForm> = {
  empNo: [
    { required: true, message: '请输入员工号', trigger: 'blur' },
    { pattern: /^\d{7}$/, message: '员工号必须为 7 位数字', trigger: 'blur' },
  ],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
}

const redirectTarget = computed(() => safeRedirect(route.query.redirect))
const registerTarget = computed(() => ({
  path: '/register',
  query: { redirect: redirectTarget.value },
}))

function safeRedirect(value: unknown): string {
  if (typeof value === 'string' && value.startsWith('/') && !value.startsWith('//')
    && !value.startsWith('/login') && !value.startsWith('/register')) {
    return value
  }
  return '/home'
}

async function submit() {
  if (submitting.value || !(await formRef.value?.validate().catch(() => false))) {
    return
  }
  submitting.value = true
  submitError.value = ''
  try {
    await authStore.login({ empNo: form.empNo, password: form.password })
    await router.replace(redirectTarget.value)
  } catch (error) {
    form.password = ''
    submitError.value = getErrorMessage(error, '登录失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.auth-page {
  display: grid;
  min-height: 100dvh;
  padding: 32px 20px;
  overflow-y: auto;
  place-items: center;
  background: radial-gradient(circle at 15% 15%, #e0f2fe 0, transparent 34%), var(--color-background);
}

.auth-panel {
  width: min(440px, 100%);
  padding: clamp(26px, 5vw, 42px);
  background: var(--color-card);
  border: 1px solid var(--color-border);
  border-radius: 18px;
  box-shadow: 0 24px 64px rgba(15, 23, 42, 0.12);
}

.auth-brand {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 30px;
  color: var(--color-primary);
}

.auth-brand strong,
.eyebrow {
  display: block;
}

.eyebrow {
  margin-bottom: 2px;
  color: var(--color-accent);
  font-size: 10px;
  letter-spacing: 0.14em;
}

.auth-heading {
  margin-bottom: 26px;
}

h1 {
  margin: 0 0 10px;
  color: var(--color-primary);
  font-size: 28px;
  letter-spacing: -0.03em;
}

.auth-heading p {
  margin: 0;
  color: var(--color-muted-foreground);
  line-height: 1.7;
}

.submit-button {
  width: 100%;
  min-height: 42px;
  margin-top: 4px;
}

.form-error {
  margin: -2px 0 14px;
  color: var(--color-destructive);
  line-height: 1.5;
}

.auth-footer {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  margin-top: 22px;
  font-size: 13px;
}

.auth-footer a {
  color: var(--color-accent);
}

@media (max-width: 480px) {
  .auth-footer {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
