import { apiFetch } from '../private-api.mjs'
import assert from 'node:assert/strict'
import { pathToFileURL } from 'node:url'

const samples = [
  ['HDFHLIP26058V082526', 12, /proportionate deduction on room rent/i],
  ['SHAHLIP26044V092526', 9, /room rent occupied by the insured person/i],
]
const question = 'How are expenses affected by the room rent limit?'

export function verifyHits(policy, hits, pages) {
  assert.ok(Array.isArray(hits) && hits.length, 'No retrieval evidence')
  for (const hit of hits) {
    assert.equal(hit.policyVersionId, policy.id, 'Wrong policy ID')
    assert.equal(hit.versionReference, policy.versionReference, 'Wrong UIN')
    const source = pages.get(hit.pageNumber)?.find(c => c.chunkNumber === hit.chunkNumber)
    assert.ok(source && source.policyVersionId === policy.id &&
      source.versionReference === policy.versionReference && source.pageNumber === hit.pageNumber &&
      source.text?.trim() && source.text === hit.text && source.heading === hit.heading,
    'Hit does not match source chunk')
  }
}

export async function run(mode, base = 'http://127.0.0.1:8081') {
  assert.ok(['check', 'index-star', 'search'].includes(mode), 'Use check, index-star or search')
  async function api(path, body) {
    const response = await apiFetch(base + '/api/policy-versions' + path, {
      signal: AbortSignal.timeout(90000), redirect: 'error',
      ...(body !== undefined && { method: 'POST' }),
      ...(body && { headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) }),
    })
    if (!response.ok) throw Error('HTTP ' + response.status + ' at ' + path)
    return response.json()
  }
  const rows = await api('')
  const policies = []
  for (const [uin, number, clause] of samples) {
    const matches = rows.filter(row => row.versionReference === uin)
    assert.equal(matches.length, 1, 'Expected exactly one catalog entry for ' + uin)
    const policy = matches[0]
    assert.ok(['EXTERNAL', 'READY'].includes(policy.state), 'Check ingestion status for ' + uin)
    const chunks = await api('/' + policy.id + '/pages/' + number + '/chunks')
    assert.ok(chunks.some(c => c.pageNumber === number && c.policyVersionId === policy.id &&
      c.versionReference === uin && clause.test(c.text.replace(/\s+/g, ' '))), 'Check source order for ' + uin)
    policies.push({ policy, number, chunks })
    console.log('Source verified', uin, 'page', number, 'chunks', chunks.length)
  }
  if (mode === 'index-star') {
    const { policy, number, chunks } = policies[1]
    assert.equal(policy.state, 'EXTERNAL', 'Skip manual indexing of managed editions')
    const result = await api('/' + policy.id + '/pages/' + number + '/index', null)
    assert.equal(result.policyVersionId, policy.id)
    assert.equal(result.versionReference, policy.versionReference)
    assert.equal(result.pageNumber, number)
    assert.equal(result.indexedChunks, chunks.length)
    console.log('Star chunks indexed', chunks.length)
  }
  if (mode === 'search') {
    for (const { policy, number, chunks } of policies) {
      const hits = await api('/' + policy.id + '/search', { question })
      const pages = new Map([[number, chunks]])
      for (const hit of hits) {
        assert.ok(Number.isSafeInteger(hit.pageNumber) && hit.pageNumber > 0)
        if (!pages.has(hit.pageNumber)) {
          pages.set(hit.pageNumber, await api('/' + policy.id + '/pages/' + hit.pageNumber + '/chunks'))
        }
      }
      verifyHits(policy, hits, pages)
      console.log('Source-matched hits', policy.versionReference, hits.length)
    }
  }
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  await run(process.argv[2] ?? 'check', process.env.POLICYLENS_BASE_URL)
}
