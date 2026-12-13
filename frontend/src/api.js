export async function request(path, options = {}) {
  const headers = new Headers(options.headers)
  if (import.meta.env.VITE_PUBLIC_DEMO === 'true' && options.method === 'POST') {
    headers.set('X-PolicyLens-Demo', '1')
  }
  if (import.meta.env.VITE_PUBLIC_DEMO !== 'true' && options.method && !['GET', 'HEAD'].includes(options.method)) {
    const { token } = await getJson('/api/auth/csrf')
    headers.set('X-CSRF-TOKEN', token)
  }
  const response = await fetch(path, { ...options, headers, mode: 'same-origin' })
  if (response.status === 401 && path !== '/api/auth/login') {
    window.dispatchEvent(new Event('staff-expired'))
  }
  if (!response.ok) {
    const details = await response.json().catch(() => null)
    const error = new Error(details?.message || `Request failed (HTTP ${response.status}).`)
    error.status = response.status
    throw error
  }
  return response.status === 204 ? null : response.json()
}

export function postJson(path, body) {
  return request(path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
}

export function getJson(path) {
  return request(path, { headers: { Accept: 'application/json' } })
}

export function formatDateTime(value) {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime())
    ? '—'
    : date.toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' })
}

export function formatBytes(bytes) {
  if (bytes == null) return '—'
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}
