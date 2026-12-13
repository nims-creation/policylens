import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'
import test from 'node:test'

test('private workspace enforces role, CSRF, session binding and review identity', {
  skip: process.env.POLICYLENS_AUTH_TEST !== '1',
}, async () => {
  const base = 'http://127.0.0.1:8081/api'
  const jar = new Map()
  const cookies = () => [...jar].map(([key, value]) => key + '=' + value).join('; ')
  let token
  async function call(path, status, body, method = body ? 'POST' : 'GET') {
    const headers = { cookie: cookies(), 'Content-Type': 'application/json' }
    if (token) headers['X-CSRF-TOKEN'] = token
    const res = await fetch(base + path, { method, headers, redirect: 'error', body: JSON.stringify(body) })
    assert.equal(res.status, status, path + ' returned ' + res.status)
    for (const line of res.headers.getSetCookie()) {
      const [key, value] = line.split(';')[0].split('=')
      jar.set(key, value)
    }
    if (res.ok && status !== 204) return res.json()
  }
  const admin = { username: 'admin', password: process.env.POLICYLENS_ADMIN_PASSWORD }
  await call('/claims/x', 401)
  await call('/auth/login', 403, admin)
  token = (await call('/auth/csrf', 200)).token
  await call('/auth/login', 401, { ...admin, password: randomUUID() })
  assert.equal((await call('/auth/login', 200, admin)).role, 'ADMIN')
  assert.equal((await call('/auth/me', 200)).username, 'admin')
  const reviewer = { username: randomUUID(), password: randomUUID(), role: 'ADMIN' }
  assert.equal((await call('/auth/register', 201, reviewer)).role, 'REVIEWER')
  await call('/auth/register', 409, reviewer)
  const saved = cookies()
  await call('/auth/logout', 204, {})
  assert.equal((await fetch(base + '/auth/me', { headers: { cookie: saved } })).status, 401)
  token = (await call('/auth/csrf', 200)).token
  await call('/auth/login', 200, reviewer)
  await call('/auth/register', 403, reviewer)
  await call('/policy-versions/1/active?active=false', 403, {}, 'PUT')
  const claim = await call('/claims', 201, { policyVersionId: 1 })
  const path = '/claims/' + claim.claimReference + '/review'
  await call(path + '/request-documents', 204, { reviewerId: 'admin', reason: 'Check signed invoice' })
  assert.equal((await call(path + '/history', 200))[0].reviewerId, reviewer.username)
  jar.set('PL_ACCESS', 'bad.' + jar.get('PL_ACCESS'))
  await call('/auth/me', 401)
})
