// Keep staff credentials and cookies restricted to the configured API.
const sessions = new Map()

async function login(origin, username, password) {
  const jar = new Map()
  function capture(response) {
    if (!response.ok) throw new Error('Staff sign-in failed (HTTP ' + response.status + ')')
    for (const line of response.headers.getSetCookie()) {
      const pair = line.split(';')[0]
      jar.set(pair.split('=')[0], pair)
    }
  }
  const cookies = () => [...jar.values()].join('; ')
  const send = (path, options = {}) => fetch(origin + '/api/auth/' + path, {
    ...options, redirect: 'error', signal: AbortSignal.timeout(15000),
  })
  const csrf = await send('csrf')
  capture(csrf)
  const { token } = await csrf.json()
  const signed = await send('login', {
    method: 'POST', body: JSON.stringify({ username, password }),
    headers: { cookie: cookies(), 'X-CSRF-TOKEN': token, 'Content-Type': 'application/json' },
  })
  capture(signed)
  await signed.json()
  return { cookie: cookies(), token, until: Date.now() + 28 * 60000 }
}

export async function apiFetch(url, options = {}) {
  const { POLICYLENS_API_USER: user, POLICYLENS_API_PASSWORD: pass, POLICYLENS_BASE_URL: base } = process.env
  if (!user && !pass) return fetch(url, options)
  const { origin, pathname, hostname, protocol } = new URL(url)
  const allowed = base ? [new URL(base).origin] : ['http://localhost:8081', 'http://127.0.0.1:8081']
  if (!allowed.includes(origin) || !pathname.startsWith('/api/')) return fetch(url, options)
  if (!user || !pass) throw new Error('Set both PolicyLens API credentials')
  if (protocol !== 'https:' && !['localhost', '127.0.0.1', '[::1]'].includes(hostname))
    throw new Error('Remote staff access requires HTTPS')
  const key = origin + '/' + user
  let session = await sessions.get(key)
  if (!session || session.until <= Date.now()) {
    if (session) sessions.delete(key)
    if (!sessions.has(key)) sessions.set(key, login(origin, user, pass))
    try { session = await sessions.get(key) } catch (error) { sessions.delete(key); throw error }
  }
  const headers = new Headers(options.headers)
  headers.set('Cookie', session.cookie)
  headers.set('X-CSRF-TOKEN', session.token)
  const response = await fetch(url, { ...options, headers, redirect: 'error' })
  if (response.status === 401 || response.status === 403) sessions.delete(key)
  return response
}
