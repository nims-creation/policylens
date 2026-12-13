import { apiFetch } from '../private-api.mjs'
import assert from 'node:assert/strict'
import test from 'node:test'
import { readFile } from 'node:fs/promises'

const base = process.env.POLICYLENS_BASE_URL || 'http://127.0.0.1:8081'
async function post(path, body, expected) {
  const response = await apiFetch(base + path, {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body),
  })
  assert.equal(response.status, expected)
  if (expected === 201) return response.json()
}

async function upload(path, bytes, name, type) {
  const data = new FormData()
  data.append('file', new Blob([bytes], { type }), name)
  const response = await apiFetch(base + path + '/documents', { method: 'POST', body: data })
  assert.equal(response.status, 201)
  return (await response.json()).documentId
}

test('photo requires review, confirmation is scoped and a later correction wins', async () => {
  const create = async () => '/api/claims/' + (await post('/api/claims', {
    policyVersionId: Number(process.env.POLICYLENS_EVAL_POLICY_ID || 3),
  }, 201)).claimReference
  const path = await create()
  // Blank pixel exercises storage and comparison without submitting data to an AI provider.
  const pixel = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=', 'base64')
  const bill = await upload(path, pixel, 'sample.png', 'image/png')
  const pdf = await readFile(new URL('../../src/main/resources/demo/claim-form.pdf', import.meta.url))
  const form = await upload(path, pdf, 'form.pdf', 'application/pdf')
  const compare = async () => (await apiFetch(base + path + '/review/amount-comparison?' +
    new URLSearchParams({ billDocumentId: bill, formDocumentId: form }))).json()
  assert.equal((await compare()).status, 'NEEDS_REVIEW')
  const endpoint = '/documents/' + bill + '/verified-amount'
  const entry = { role: 'BILL', pageNumber: 1, reviewerId: 'synthetic', amountInr: 13500 }
  await post(await create() + endpoint, entry, 404)
  await post(path + endpoint, { ...entry, pageNumber: 2 }, 400)
  await post(path + endpoint, { ...entry, amountInr: -1 }, 400)
  await post(path + endpoint, entry, 204)
  const result = await compare()
  assert.equal(result.billTotal.source, 'REVIEWER')
  assert.equal(result.difference, 14900)
  await post(path + endpoint, { ...entry, amountInr: 28400 }, 204)
  assert.equal((await compare()).status, 'MATCH')
})
