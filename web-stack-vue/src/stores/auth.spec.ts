import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { useAuthStore } from './auth'

const api = vi.hoisted(() => ({
  getCurrentUser: vi.fn(),
  login: vi.fn(),
  register: vi.fn(),
  logout: vi.fn(),
  changePassword: vi.fn(),
}))

vi.mock('@/api/auth', () => api)

describe('useAuthStore', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
  })

  it('启动时静默恢复访客身份', async () => {
    api.getCurrentUser.mockResolvedValue({ authenticated: false, user: null })
    const store = useAuthStore()

    await store.initialize()

    expect(store.status).toBe('guest')
    expect(store.user).toBeNull()
  })

  it('登录后不把密码保存在状态中', async () => {
    api.login.mockResolvedValue({ empNo: '2036377', name: '默认用户' })
    const store = useAuthStore()

    await store.login({ empNo: '2036377', password: 'ValidPass1!' })

    expect(store.status).toBe('authenticated')
    expect(JSON.stringify(store.$state)).not.toContain('ValidPass1!')
  })

  it('退出请求成功后降级为访客，失败时保持原状态', async () => {
    api.login.mockResolvedValue({ empNo: '2036377', name: '默认用户' })
    const store = useAuthStore()
    await store.login({ empNo: '2036377', password: 'ValidPass1!' })
    api.logout.mockRejectedValueOnce(new Error('网络异常'))

    await expect(store.logout()).rejects.toThrow('网络异常')
    expect(store.status).toBe('authenticated')

    api.logout.mockResolvedValue(undefined)
    await store.logout()
    expect(store.status).toBe('guest')
  })

  it('修改密码成功后当前会话降级为访客', async () => {
    api.login.mockResolvedValue({ empNo: '2036377', name: '默认用户' })
    api.changePassword.mockResolvedValue(undefined)
    const store = useAuthStore()
    await store.login({ empNo: '2036377', password: 'ValidPass1!' })

    await store.changePassword({
      currentPassword: 'ValidPass1!',
      newPassword: 'NewValid2!',
      confirmPassword: 'NewValid2!',
    })

    expect(store.status).toBe('guest')
  })

  it('会话失效回调后回到访客状态', () => {
    const store = useAuthStore()
    store.markExpired()
    expect(store.status).toBe('guest')
  })
})
