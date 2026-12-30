import { apiGet, apiPost, apiPut } from '@/utils/request'
import type { LoginVO, UserVO } from '@/types/domain'

export type AuthCodeScene = 'REGISTER' | 'LOGIN' | 'RESET_PASSWORD'

export interface RegisterPayload {
  username: string
  email: string
  password: string
  nickname?: string
  code: string
}

export interface LoginPayload {
  loginType: 'PASSWORD' | 'EMAIL_CODE'
  account?: string
  password?: string
  email?: string
  code?: string
}

export interface UpdateProfilePayload {
  nickname: string
}

export interface ChangePasswordPayload {
  oldPassword: string
  newPassword: string
}

export function sendAuthCode(email: string, scene: AuthCodeScene) {
  return apiPost<void>('/v1/auth/send-code', { email, scene })
}

export function registerAccount(payload: RegisterPayload) {
  return apiPost<UserVO>('/v1/auth/register', payload)
}

export function loginAccount(payload: LoginPayload) {
  return apiPost<LoginVO>('/v1/auth/login', payload)
}

export function logoutAccount() {
  return apiPost<void>('/v1/auth/logout', undefined, { silentError: true })
}

export function getCurrentUser(silentError = false) {
  return apiGet<UserVO>('/v1/users/me', { silentError })
}

export function updateCurrentUser(payload: UpdateProfilePayload) {
  return apiPut<UserVO>('/v1/users/me', payload)
}

export function changePassword(payload: ChangePasswordPayload) {
  return apiPut<void>('/v1/users/me/password', payload)
}
