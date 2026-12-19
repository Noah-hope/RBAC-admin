import { defineStore } from 'pinia'
import { ref } from 'vue'
import { ApiError, http, TOKEN_KEY } from '../api/http'
import type { AuthUser, LoginResult } from '../api/types'
export const useSession = defineStore('session', () => {
  const user = ref<AuthUser | null>(null)
  const restoreError = ref('')
  let restored = false
  function clear() {
    user.value = null
    sessionStorage.removeItem(TOKEN_KEY)
    restoreError.value = ''
    restored = true
  }
  http.onUnauthorized = clear
  async function refresh() {
    const token = sessionStorage.getItem(TOKEN_KEY)
    const current = await http.request<AuthUser>('/auth/me')
    if (token === sessionStorage.getItem(TOKEN_KEY)) user.value = current
  }
  async function login(username: string, password: string) {
    const result = await http.request<LoginResult>('/auth/login', {
      method: 'POST',
      body: JSON.stringify({ username, password, systems: ['permission-center'] }),
      anonymous: true,
    })
    sessionStorage.setItem(TOKEN_KEY, result.accessToken)
    await restore(true)
    if (!user.value) throw new Error(restoreError.value || '会话已失效，请重新登录。')
  }
  async function restore(force = false) {
    if (restored && !force) return
    restored = true
    restoreError.value = ''
    if (!sessionStorage.getItem(TOKEN_KEY)) return
    try {
      await refresh()
    } catch (error) {
      if (!(error instanceof ApiError && error.status === 401))
        restoreError.value = (error as Error).message
    }
  }
  async function logout() {
    try {
      await http.request('/auth/logout', { method: 'POST' })
      clear()
    } catch (error) {
      if (!(error instanceof ApiError && error.status === 401)) throw error
    }
  }
  function has(permission?: string) {
    return !permission || !!user.value?.permissions.includes(permission)
  }
  return {
    user,
    restoreError,
    has,
    login,
    restore,
    logout,
    clear,
    refresh,
  }
})
