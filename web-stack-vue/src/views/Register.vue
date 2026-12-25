<template>
  <main class="auth-page">
    <section class="auth-panel" aria-labelledby="register-title">
      <div class="auth-brand">
        <img src="/stack-logo.svg" alt="" width="44" height="44" />
        <div>
          <span class="eyebrow">CREATE ACCOUNT</span>
          <strong>斯塔克工具</strong>
        </div>
      </div>

      <div class="auth-heading">
        <h1 id="register-title">注册工具账户</h1>
        <p>员工号注册后不可修改；同一员工号只能注册一次。</p>
      </div>

      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent>
        <el-form-item label="7 位员工号" prop="empNo">
          <el-input v-model="form.empNo" maxlength="7" inputmode="numeric" autocomplete="username" placeholder="例如 0123456" />
        </el-form-item>
        <el-form-item label="姓名" prop="name">
          <el-input v-model="form.name" maxlength="50" autocomplete="name" placeholder="请输入姓名" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="form.password" type="password" show-password autocomplete="new-password" placeholder="8 位以上，包含大小写、数字和特殊字符" />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirmPassword">
          <el-input v-model="form.confirmPassword" type="password" show-password autocomplete="new-password" placeholder="再次输入密码" @keyup.enter="submit" />
        </el-form-item>

        <p v-if="submitError" class="form-error" role="alert">{{ submitError }}</p>

        <el-button class="submit-button" type="primary" native-type="submit" :loading="submitting" :disabled="submitting" @click="submit">
          注册并登录
        </el-button>
      </el-form>

      <div class="auth-footer">
        <router-link :to="loginTarget">已有账户？登录</router-link>
        <router-link to="/home">以访客身份返回首页</router-link>
      </div>
    </section>
  </main>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import type { FormInstance, FormItemRule, FormRules } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { getErrorMessage } from '@/utils/errors'
import { validateNewPassword } from '@/utils/passwordPolicy'

interface RegisterForm {
  empNo: string
  name: string
  password: string
  confirmPassword: string
}

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const formRef = ref<FormInstance>()
const submitting = ref(false)
const submitError = ref('')
const form = reactive<RegisterForm>({ empNo: '', name: '', password: '', confirmPassword: '' })

const passwordValidator: FormItemRule['validator'] = (_rule, value: string, callback) => {
  const message = validateNewPassword(value, form.empNo, form.name)
  message ? callback(new Error(message)) : callback()
}
const confirmValidator: FormItemRule['validator'] = (_rule, value: string, callback) => {
  value === form.password ? callback() : callback(new Error('两次输入的密码不一致'))
}
const rules: FormRules<RegisterForm> = {
  empNo: [
    { required: true, message: '请输入员工号', trigger: 'blur' },
    { pattern: /^\d{7}$/, message: '员工号必须为 7 位数字', trigger: 'blur' },
  ],
  name: [{ required: true, whitespace: true, message: '请输入姓名', trigger: 'blur' }],
  password: [{ required: true, validator: passwordValidator, trigger: 'blur' }],
  confirmPassword: [{ required: true, validator: confirmValidator, trigger: 'blur' }],
}

const redirectTarget = computed(() => {
  const value = route.query.redirect
  return typeof value === 'string' && value.startsWith('/') && !value.startsWith('//')
    ? value : '/home'
})
const loginTarget = computed(() => ({ path: '/login', query: { redirect: redirectTarget.value } }))

async function submit() {
  if (submitting.value || !(await formRef.value?.validate().catch(() => false))) {
    return
  }
  submitting.value = true
  submitError.value = ''
  try {
    await authStore.register({ ...form })
    await router.replace(redirectTarget.value)
  } catch (error) {
    form.password = ''
    form.confirmPassword = ''
    submitError.value = getErrorMessage(error, '注册失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.auth-page { display: grid; min-height: 100dvh; padding: 32px 20px; overflow-y: auto; place-items: center; background: radial-gradient(circle at 15% 15%, #e0f2fe 0, transparent 34%), var(--color-background); }
.auth-panel { width: min(480px, 100%); padding: clamp(26px, 5vw, 42px); background: var(--color-card); border: 1px solid var(--color-border); border-radius: 18px; box-shadow: 0 24px 64px rgba(15, 23, 42, 0.12); }
.auth-brand { display: flex; align-items: center; gap: 12px; margin-bottom: 28px; color: var(--color-primary); }
.auth-brand strong, .eyebrow { display: block; }
.eyebrow { margin-bottom: 2px; color: var(--color-accent); font-size: 10px; letter-spacing: 0.14em; }
.auth-heading { margin-bottom: 24px; }
h1 { margin: 0 0 10px; color: var(--color-primary); font-size: 28px; letter-spacing: -0.03em; }
.auth-heading p { margin: 0; color: var(--color-muted-foreground); line-height: 1.7; }
.submit-button { width: 100%; min-height: 42px; margin-top: 4px; }
.form-error { margin: -2px 0 14px; color: var(--color-destructive); line-height: 1.5; }
.auth-footer { display: flex; justify-content: space-between; gap: 12px; margin-top: 22px; font-size: 13px; }
.auth-footer a { color: var(--color-accent); }
@media (max-width: 480px) { .auth-footer { align-items: flex-start; flex-direction: column; } }
</style>
