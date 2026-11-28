import axios, { type InternalAxiosRequestConfig } from 'axios'
import { store } from '../redux/store'
import { setSession } from '../redux/slices/auth'
import type { Session } from '../types'

const config = {
  baseURL: import.meta.env.VITE_API_URL || '/api',
  timeout: 30000,
  withCredentials: true,
}
const auth = axios.create({ ...config, headers: { 'X-Requested-With': 'CarRental' } })
export const api = axios.create(config)

async function withSessionLock<T>(operation: () => Promise<T>): Promise<T> {
  return navigator.locks ? await navigator.locks.request('carrental-refresh', operation) : await operation()
}

let refreshing: Promise<Session | null> | undefined
export function refresh() {
  if (!refreshing) {
    async function rotate() {
      const { data } = await auth.post<Session>('/auth/refresh')
      return data
    }
    refreshing = withSessionLock(rotate).catch(() => null).then((session) => {
      store.dispatch(setSession(session))
      return session
    }).finally(() => { refreshing = undefined })
  }
  return refreshing
}

api.interceptors.request.use((request) => {
  const token = store.getState().auth.session?.accessToken
  if (token) request.headers.set('Authorization', 'Bearer ' + token)
  return request
})
api.interceptors.response.use((response) => response, async (error) => {
  const request = error.config as (InternalAxiosRequestConfig & { retried?: boolean }) | undefined
  if (error.response?.status === 401 && request && !request.retried && store.getState().auth.session) {
    request.retried = true
    const current = store.getState().auth.session?.accessToken
    const token = request.headers.get('Authorization') === 'Bearer ' + current
      ? (await refresh())?.accessToken : current
    if (token) return api(request)
  }
  throw error
})

export async function authenticate(mode: 'login' | 'register', data: { name?: string; email: string; password: string }) {
  await refreshing
  return withSessionLock(async () => {
    const response = await auth.post<Session>('/auth/' + mode, data)
    store.dispatch(setSession(response.data))
    return response.data.user
  })
}

export async function signOut() {
  await refreshing
  await withSessionLock(async () => {
    await auth.post('/auth/logout')
    store.dispatch(setSession(null))
  })
}

export function message(error: unknown) {
  if (axios.isAxiosError(error)) {
    return error.response?.data?.message || (error.response ? 'The request could not be completed.' : 'Unable to reach the server. Try again.')
  }
  return error instanceof Error ? error.message : 'Something went wrong.'
}

export function url(path: string, params: Record<string, string | number | null | undefined> = {}) {
  const query = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value !== '' && value !== undefined && value !== null) query.set(key, String(value))
  }
  return query.size ? path + '?' + query.toString() : path
}
