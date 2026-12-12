import assert from 'node:assert/strict'
import test from 'node:test'
import { verifyHits } from './policy-isolation.mjs'

const policy = { id: 7, versionReference: 'A' }
const hit = { policyVersionId: 7, versionReference: 'A', pageNumber: 9, chunkNumber: 1, text: 'Clause A', heading: null }
const pages = new Map([[9, [hit]]])
test('accepts matching evidence', () => verifyHits(policy, [{ ...hit, score: 0.8 }], pages))
test('empty retrieval cannot pass isolation', () => assert.throws(() => verifyHits(policy, [], pages)))
for (const patch of [{ policyVersionId: 8 }, { versionReference: 'B' }, { text: 'Clause B' },
  { heading: 'B' }, { pageNumber: 10 }, { chunkNumber: 2 }]) {
  test('rejects mismatched ' + Object.keys(patch)[0] + ' even after a valid hit', () => {
    assert.throws(() => verifyHits(policy, [hit, { ...hit, ...patch }], pages))
  })
}
