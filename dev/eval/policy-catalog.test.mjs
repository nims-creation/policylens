import { apiFetch } from '../private-api.mjs'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'
import { randomUUID } from 'node:crypto'

const base = process.env.POLICYLENS_BASE_URL || 'http://127.0.0.1:8081'
const root = base + '/api/policy-versions'
const version = 'TEST-' + randomUUID()
async function upload(bytes, reference = version) {
  const data = new FormData()
  data.append('file', new Blob([bytes], { type: 'application/pdf' }), 'sample.pdf')
  const query = new URLSearchParams({ insurerName: 'Synthetic', productName: 'Example', versionReference: reference })
  return apiFetch(root + '?' + query, { method: 'POST', body: data })
}

test('catalog onboarding on disposable DB with indexing disabled', async () => {
  assert.equal((await upload('invalid')).status, 422)
  const pdf = await readFile(new URL('../../src/main/resources/demo/hospital-bill.pdf', import.meta.url))
  const bytes = Buffer.concat([pdf, Buffer.from('\n% ' + version + '\n')])
  const result = await upload(bytes)
  assert.equal(result.status, 202)
  const row = await result.json()
  const url = root + '/' + row.id
  assert.equal(row.active, false)
  assert.equal(row.state, 'QUEUED')
  assert.equal(row.totalPages, 1)
  assert.equal((await upload(bytes, version + '-duplicate')).status, 409)
  assert.equal((await upload(pdf, version.toLowerCase())).status, 409)
  const list = await (await apiFetch(root)).json()
  assert.equal(list.filter(item => item.versionReference.startsWith(version)).length, 1)
  assert.equal((await apiFetch(url + '/active?active=true', { method: 'PUT' })).status, 409)
  assert.equal((await apiFetch(url + '/retry', { method: 'POST' })).status, 409)
  assert.equal((await apiFetch(url + '/pages/2')).status, 404)
  const page = await (await apiFetch(url + '/pages/1')).json()
  assert.match(page.text, /24,800/)
  assert.equal((await apiFetch(base + '/api/claims', { method: 'POST',
    headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ policyVersionId: row.id }) })).status, 400)
})
