import axios, { AxiosError, type AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import type { BaseResponse } from '@/types/api'

export interface ApiRequestConfig extends AxiosRequestConfig {
  silentError?: boolean
}

export const TOKEN_STORAGE_KEY = 'fridgechef-token'
export const USER_STORAGE_KEY = 'fridgechef-user'
export const SPACE_ID_STORAGE_KEY = 'fridgechef-space-id'

let unauthorizedHandler: (() => void) | null = null

export function setUnauthorizedHandler(handler: () => void) {
  unauthorizedHandler = handler
}

export function clearLocalAuthState() {
  try {
    localStorage.removeItem(TOKEN_STORAGE_KEY)
    localStorage.removeItem(USER_STORAGE_KEY)
    localStorage.removeItem(SPACE_ID_STORAGE_KEY)
  } catch {
    // 忽略本地存储访问异常
  }
}

function handleUnauthorized() {
  clearLocalAuthState()
  if (unauthorizedHandler) {
    unauthorizedHandler()
  }
}

const request = axios.create({
  baseURL: '/api',
  timeout: 30000,
})

request.interceptors.request.use((config) => {
  config.headers = config.headers ?? {}

  const token = localStorage.getItem(TOKEN_STORAGE_KEY)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }

  const spaceId = localStorage.getItem(SPACE_ID_STORAGE_KEY)
  if (spaceId) {
    config.headers['X-Space-Id'] = spaceId
  }

  return config
})

request.interceptors.response.use(
  (response) => {
    const cfg = response.config as ApiRequestConfig
    if (cfg.responseType === 'blob') {
      return response
    }
    const payload = response.data as BaseResponse<unknown>
    if (payload && typeof payload.code === 'number' && payload.code !== 200) {
      const msg = payload.message || '请求处理失败'
      if (payload.code === 401) {
        handleUnauthorized()
      }
      if (!cfg.silentError) {
        ElMessage.error(msg)
      }
      return Promise.reject(new Error(msg))
    }
    return response
  },
  (error: AxiosError<BaseResponse<unknown>>) => {
    const cfg = (error.config ?? {}) as ApiRequestConfig
    const status = error.response?.status
    const message = error.response?.data?.message || error.message || '网络请求异常，请稍后重试'

    if (status === 401) {
      handleUnauthorized()
    }
    if (!cfg.silentError) {
      ElMessage.error(message)
    }
    return Promise.reject(new Error(message))
  },
)

export async function apiGet<T>(url: string, config?: ApiRequestConfig): Promise<T> {
  const res = await request.get<BaseResponse<T>>(url, config)
  return res.data.data
}

export async function apiPost<T>(
  url: string,
  data?: unknown,
  config?: ApiRequestConfig,
): Promise<T> {
  const res = await request.post<BaseResponse<T>>(url, data, config)
  return res.data.data
}

export async function apiPut<T>(
  url: string,
  data?: unknown,
  config?: ApiRequestConfig,
): Promise<T> {
  const res = await request.put<BaseResponse<T>>(url, data, config)
  return res.data.data
}

export async function apiPatch<T>(
  url: string,
  data?: unknown,
  config?: ApiRequestConfig,
): Promise<T> {
  const res = await request.patch<BaseResponse<T>>(url, data, config)
  return res.data.data
}

export async function apiDelete<T>(url: string, config?: ApiRequestConfig): Promise<T> {
  const res = await request.delete<BaseResponse<T>>(url, config)
  return res.data.data
}

export default request
