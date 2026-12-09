import assert from 'node:assert/strict'
import test from 'node:test'

const origin = process.env.POLICYLENS_BASE_URL || 'http://127.0.0.1:8081'
const open = cookie => fetch(origin + '/api/demo/claim', {
  method: 'POST', headers: { 'X-PolicyLens-Demo': '1', ...(cookie ? { cookie } : {}) },
})

test('two visitors have isolated claims, original amounts, and independent review histories', async () => {
  assert.equal((await fetch(origin + '/api/demo/claim', { method: 'POST' })).status, 404)
  const first = await open()
  assert.equal(first.status, 200)
  const cookie = first.headers.get('set-cookie').split(';')[0]
  const claim = await first.json()
  const path = origin + '/api/claims/' + claim.claimReference
  assert.equal((await (await open(cookie)).json()).claimReference, claim.claimReference)
  const other = await open()
  const otherCookie = other.headers.get('set-cookie').split(';')[0]
  assert.notEqual((await other.json()).claimReference, claim.claimReference)
  assert.equal((await fetch(path, { headers: { cookie: otherCookie } })).status, 404)
  const get = async suffix => {
    const response = await fetch(path + suffix, { headers: { cookie } })
    assert.equal(response.status, 200)
    return response.json()
  }
  const docs = await get('/documents')
  const id = name => docs.find(doc => doc.originalFilename === name).documentId
  const query = new URLSearchParams({ billDocumentId: id('hospital-bill.pdf'), formDocumentId: id('claim-form.pdf') })
  assert.equal((await get('/review/amount-comparison?' + query)).difference, 3600)
  assert.deepEqual(await get('/review/history'), [])
  const decision = await fetch(path + '/review/request-documents', {
    method: 'POST', headers: { cookie, 'Content-Type': 'application/json', 'X-PolicyLens-Demo': '1' },
    body: JSON.stringify({ reviewerId: 'demo-reviewer', reason: 'Please explain the INR 3600 difference.' }),
  })
  assert.ok(decision.ok)
  assert.equal((await get('/review/history')).length, 1)
  assert.equal((await fetch(path + '/documents', { method: 'POST', headers: { cookie, 'X-PolicyLens-Demo': '1' } })).status, 404)
})
