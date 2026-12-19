import { useEffect } from 'react'

export default function useDashboardPolling(load, autoRefresh, refreshVersion) {
  useEffect(() => {
    const controller = new AbortController()
    let timer

    async function refresh() {
      await load(controller.signal)
      if (autoRefresh && !controller.signal.aborted) {
        timer = window.setTimeout(refresh, 15000)
      }
    }

    void refresh()
    return () => {
      controller.abort()
      window.clearTimeout(timer)
    }
  }, [load, autoRefresh, refreshVersion])
}
