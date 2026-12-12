import { useEffect, useState } from 'react'
import { request } from './api.js'

export const catalogUrl = '/api/policy-versions'

export function isIndexing(item) {
  return ['QUEUED', 'RUNNING', 'RETRY_WAIT'].includes(item.state)
}

export function usePolicyCatalog() {
  const [items, setItems] = useState(null)
  const [error, setError] = useState('')
  const [revision, setRevision] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    let timer
    async function load() {
      try {
        const result = await request(catalogUrl, { signal: controller.signal })
        if (controller.signal.aborted) return
        if (!Array.isArray(result)) throw new Error('Unexpected policy list.')
        setItems(result)
        setError('')
        if (result.some(isIndexing)) timer = setTimeout(load, 3000)
      } catch (err) {
        if (!controller.signal.aborted) setError(err.message)
      }
    }
    load()
    return () => {
      controller.abort()
      clearTimeout(timer)
    }
  }, [revision])

  return { items, error, refresh: () => setRevision(n => n + 1) }
}
