<template>
  <el-dialog
    :model-value="modelValue"
    title="修改密码"
    width="min(460px, calc(100vw - 32px))"
    :close-on-click-modal="!submitting"
    :close-on-press-escape="!submitting"
    :show-close="!submitting"
    destroy-on-close
    @update:model-value="updateVisible"
    @closed="resetForm"
  >
    <p class="dialog-description">修改成功后，当前会话将失效，需要使用新密码重新登录。</p>
    <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent>
      <el-form-item label="原密码" prop="currentPassword">
        <el-input v-model="form.currentPassword" type="password" show-password autocomplete="current-password" />
      </el-form-item>
      <el-form-item label="新密码" prop="newPassword">
        <el-input v-model="form.newPassword" type="password" show-password autocomplete="new-password" placeholder="8 位以上，包含大小写、数字和特殊字符" />
      </el-form-item>
      <el-form-item label="确认新密码" prop="confirmPassword">
        <el-input v-model="form.confirmPassword" type="password" show-password autocomplete="new-password" @keyup.enter="submit" />
      </el-form-item>
      <p v-if="submitError" class="form-error" role="alert">{{ submitError }}</p>
    </el-form>
    <template #footer>
      <el-button :disabled="submitting" @click="updateVisible(false)">取消</el-button>
      <el-button type="primary" :loading="submitting" :disabled="submitting" @click="submit">确认修改</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import type { FormInstance, FormItemRule, FormRules } from 'element-plus'
import { ElMessage } from 'element-plus'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { getErrorMessage } from '@/utils/errors'
import { validateNewPassword } from '@/utils/passwordPolicy'

interface PasswordForm {
  currentPassword: string
  newPassword: string
  confirmPassword: string
}

defineProps<{ modelValue: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [value: boolean] }>()
const router = useRouter()
const authStore = useAuthStore()
const formRef = ref<FormInstance>()
const submitting = ref(false)
const submitError = ref('')
const form = reactive<PasswordForm>({ currentPassword: '', newPassword: '', confirmPassword: '' })

const newPasswordValidator: FormItemRule['validator'] = (_rule, value: string, callback) => {
  const message = validateNewPassword(value, authStore.user?.empNo ?? '', authStore.user?.name ?? '')
  message ? callback(new Error(message)) : callback()
}
const confirmValidator: FormItemRule['validator'] = (_rule, value: string, callback) => {
  value === form.newPassword ? callback() : callback(new Error('两次输入的新密码不一致'))
}
const rules: FormRules<PasswordForm> = {
  currentPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [{ required: true, validator: newPasswordValidator, trigger: 'blur' }],
  confirmPassword: [{ required: true, validator: confirmValidator, trigger: 'blur' }],
}

function updateVisible(value: boolean) {
  if (!submitting.value) {
    emit('update:modelValue', value)
  }
}

function resetForm() {
  form.currentPassword = ''
  form.newPassword = ''
  form.confirmPassword = ''
  submitError.value = ''
  submitting.value = false
}

async function submit() {
  if (submitting.value || !(await formRef.value?.validate().catch(() => false))) {
    return
  }
  submitting.value = true
  submitError.value = ''
  try {
    await authStore.changePassword({ ...form })
    emit('update:modelValue', false)
    ElMessage.success('密码已修改，请重新登录')
    await router.replace('/login')
  } catch (error) {
    form.currentPassword = ''
    form.newPassword = ''
    form.confirmPassword = ''
    submitError.value = getErrorMessage(error, '修改密码失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.dialog-description {
  margin: 0 0 18px;
  color: var(--color-muted-foreground);
  line-height: 1.65;
}

.form-error {
  margin: -2px 0 0;
  color: var(--color-destructive);
}
</style>
