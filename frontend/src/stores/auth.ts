import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import {
  getCurrentUser,
  loginAccount,
  logoutAccount,
  registerAccount,
  type LoginPayload,
  type RegisterPayload,
} from '@/api/auth'
import {
  clearLocalAuthState,
  TOKEN_STORAGE_KEY,
  USER_STORAGE_KEY,
} from '@/utils/request'
import type { UserVO } from '@/types/domain'

function loadStoredUser(): UserVO | null {
  try {
    const raw = localStorage.getItem(USER_STORAGE_KEY)
    return raw ? (JSON.parse(raw) as UserVO) : null
  } catch {
    return null
  }
}

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string>(localStorage.getItem(TOKEN_STORAGE_KEY) || '')
  const user = ref<UserVO | null>(loadStoredUser())
  const initialized = ref(false)

  const isAuthenticated = computed(() => Boolean(token.value))

  function persistSession(nextToken: string, nextUser: UserVO | null) {
    token.value = nextToken
    user.value = nextUser
    localStorage.setItem(TOKEN_STORAGE_KEY, nextToken)
    if (nextUser) {
      localStorage.setItem(USER_STORAGE_KEY, JSON.stringify(nextUser))
    } else {
      localStorage.removeItem(USER_STORAGE_KEY)
    }
  }

  function clearAuth() {
    token.value = ''
    user.value = null
    initialized.value = false
    clearLocalAuthState()
  }

  async function ensureSession(): Promise<boolean> {
    if (!token.value) {
      initialized.value = true
      return false
    }
    if (initialized.value && user.value) {
      return true
    }
    try {
      const me = await getCurrentUser(true)
      user.value = me
      localStorage.setItem(USER_STORAGE_KEY, JSON.stringify(me))
      initialized.value = true
      return true
    } catch {
      clearAuth()
      return false
    }
  }

  async function login(payload: LoginPayload) {
    const res = await loginAccount(payload)
    persistSession(res.token, res.user)
    initialized.value = true
    return res
  }

  async function register(payload: RegisterPayload) {
    return registerAccount(payload)
  }

  async function logout() {
    try {
      if (token.value) {
        await logoutAccount()
      }
    } finally {
      clearAuth()
    }
  }

  function updateUserLocal(nextUser: UserVO) {
    user.value = nextUser
    localStorage.setItem(USER_STORAGE_KEY, JSON.stringify(nextUser))
  }

  return {
    token,
    user,
    initialized,
    isAuthenticated,
    ensureSession,
    login,
    register,
    logout,
    clearAuth,
    updateUserLocal,
  }
})
