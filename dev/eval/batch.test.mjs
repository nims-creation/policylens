import { apiFetch } from '../private-api.mjs'
import assert from 'node:assert/strict'
import test from 'node:test'
import { randomUUID } from 'node:crypto'
import { setTimeout as delay } from 'node:timers/promises'

test('retries reuse a batch, conflicts are rejected, missing documents finish separately', async () => {
  const url = (process.env.POLICYLENS_BASE_URL || 'http://127.0.0.1:8081') + '/api/review-batches/' + randomUUID()
  const items = [{ claimReference: 'CL-' + randomUUID(), billDocumentId: 1, formDocumentId: 2 }]
  const submit = body => apiFetch(url, { method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) })
  assert.equal((await submit(items)).status, 202)
  assert.equal((await submit(items)).status, 202)
  assert.equal((await submit([...items, ...items])).status, 409)
  for (let i = 0; i < 60; i++) {
    const rows = await (await apiFetch(url)).json()
    assert.equal(rows.length, 1)
    if (rows[0].outcome === 'NOT_FOUND') return
    assert.equal(rows[0].outcome, 'PENDING')
    await delay(250)
  }
  assert.fail('Batch did not finish')
})
