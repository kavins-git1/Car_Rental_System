import { useCallback, useEffect, useState } from 'react'
import { api, message } from '../services/api'

export function useQuery<T>(path: string | null) {
  const [result, setResult] = useState<{ path: string; data?: T; error?: string }>({ path: '' })
  const [version, setVersion] = useState(0)
  const reload = useCallback(() => setVersion((previous) => previous + 1), [])
  useEffect(() => {
    if (!path) return
    const controller = new AbortController()
    api.get<T>(path, { signal: controller.signal }).then(
      ({ data }) => { if (!controller.signal.aborted) setResult({ path, data }) },
      (error) => { if (!controller.signal.aborted) setResult({ path, error: message(error) }) },
    )
    return () => controller.abort()
  }, [path, version])
  return {
    data: result.path === path ? result.data : undefined,
    error: result.path === path ? result.error : undefined,
    loading: !!path && result.path !== path,
    reload,
  }
}
