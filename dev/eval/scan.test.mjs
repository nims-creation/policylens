import { apiFetch } from '../private-api.mjs'
import assert from 'node:assert/strict'
import test from 'node:test'
import { readFile } from 'node:fs/promises'

test('image-only hospital bill yields the printed identifier and final amount', async () => {
  const origin = process.env.POLICYLENS_BASE_URL || 'http://127.0.0.1:8081'
  const created = await apiFetch(origin + '/api/claims', { method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ policyVersionId: Number(process.env.POLICYLENS_EVAL_POLICY_ID || 3) }) })
  assert.equal(created.status, 201)
  const path = origin + '/api/claims/' + (await created.json()).claimReference + '/documents'
  const form = new FormData()
  const pdf = await readFile(new URL('./fixtures/scanned-hospital-bill.pdf', import.meta.url))
  form.append('file', new Blob([pdf], { type: 'application/pdf' }), 'scan.pdf')
  const saved = await apiFetch(path, { method: 'POST', body: form })
  assert.equal(saved.status, 201)
  const response = await apiFetch(path + '/' + (await saved.json()).documentId + '/scan?page=1',
    { method: 'POST', signal: AbortSignal.timeout(90000) })
  assert.equal(response.status, 200)
  const result = await response.json()
  assert.equal(result.pageNumber, 1)
  assert.equal(result.fields.amountInr, 24800)
  assert.equal(result.fields.billNumber, 'SCAN-DEMO-042')
  assert.deepEqual(result.missingFields, [])
})
