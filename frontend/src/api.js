export async function request(path, options = {}) {
  const response = await fetch(path, options)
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
