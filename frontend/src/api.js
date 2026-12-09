export async function request(path, options = {}) {
  const headers = new Headers(options.headers)
  if (import.meta.env.VITE_PUBLIC_DEMO === 'true' && options.method === 'POST') {
    headers.set('X-PolicyLens-Demo', '1')
  }
  const response = await fetch(path, { ...options, headers })
  if (!response.ok) {
    const details = await response.json().catch(() => null)
    throw new Error(details?.message || `Request failed (HTTP ${response.status}).`)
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
