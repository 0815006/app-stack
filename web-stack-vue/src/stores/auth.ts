import { ref } from 'vue'
import { defineStore } from 'pinia'
import * as authApi from '@/api/auth'
import type { AuthUser, ChangePasswordInput, LoginInput, RegisterInput } from '@/api/auth'
import { setUnauthorizedHandler } from '@/utils/request'

export type AuthStatus = 'unknown' | 'guest' | 'authenticated'

export const useAuthStore = defineStore('auth', () => {
  const status = ref<AuthStatus>('unknown')
  const user = ref<AuthUser | null>(null)
  let initializePromise: Promise<void> | null = null

  function markGuest() {
    status.value = 'guest'
    user.value = null
  }

  function markAuthenticated(authenticatedUser: AuthUser) {
    status.value = 'authenticated'
    user.value = authenticatedUser
  }

  setUnauthorizedHandler(markGuest)

  function initialize(): Promise<void> {
    if (!initializePromise) {
      initializePromise = authApi.getCurrentUser()
        .then((current) => {
          if (current.authenticated && current.user) {
            markAuthenticated(current.user)
          } else {
            markGuest()
          }
        })
        .catch(() => {
          // 网络不可用时保持未知状态，由后续导航或人工操作重试。
          status.value = 'unknown'
          user.value = null
        })
        .finally(() => {
          initializePromise = null
        })
      }
    return initializePromise
  }

  async function login(input: LoginInput) {
    const authenticatedUser = await authApi.login(input)
    markAuthenticated(authenticatedUser)
    return authenticatedUser
  }

  async function register(input: RegisterInput) {
    const authenticatedUser = await authApi.register(input)
    markAuthenticated(authenticatedUser)
    return authenticatedUser
  }

  async function logout() {
    await authApi.logout()
    markGuest()
  }

  async function changePassword(input: ChangePasswordInput) {
    await authApi.changePassword(input)
    markGuest()
  }

  return {
    status,
    user,
    initialize,
    login,
    register,
    logout,
    changePassword,
    markExpired: markGuest,
  }
})
