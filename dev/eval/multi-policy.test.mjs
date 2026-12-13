import test from 'node:test'
import assert from 'node:assert/strict'
import { mkdtemp, readFile, rm } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { pathToFileURL } from 'node:url'
import { cases, editions } from './multi-cases.mjs'
import { grade, run } from './multi-policy.mjs'
import { parseReport } from '../../frontend/src/evaluation/report.js'

test('balanced edition coverage and unique question IDs', () => {
  assert.equal(new Set(cases.map(c => c.id)).size, 52)
  assert.equal(new Set(cases.map(c => c.question)).size, 52)
  for (const key of Object.keys(editions)) {
    const group = cases.filter(c => c.policy === key)
    assert.deepEqual(['supported','missing','injection'].map(k => group.filter(c => c.kind === k).length), [20,3,3])
    assert(group.every(c => c.reference && (c.kind !== 'supported' || (c.anchor && c.page && c.chunk))))
  }
})

const policy = { id: 1, versionReference: editions.hdfc }
const item = cases.find(c => c.id === 'hdfc-ratio')
const chunk = { policyVersionId: 1, versionReference: editions.hdfc, pageNumber: 12, chunkNumber: 2, heading: null, text: item.anchor }
const sources = new Map([[12, { page: chunk, chunks: [chunk] }]])
const answer = { status: 'ANSWERED', answer: 'example', citations: [chunk] }
const abstain = { status: 'INSUFFICIENT_EVIDENCE', answer: 'The retrieved policy passages do not provide enough information to answer this question.', citations: [] }

test('untitled chunk matches exactly, wrong edition or text fails, empty hits count as misses', () => {
  assert.deepEqual(grade(item, policy, sources, [chunk], answer), { rank: 1, recall3: true, citation: true })
  assert.equal(grade(item, policy, sources, [], answer).recall3, false)
  for (const change of [{ text: 'x' }, { versionReference: editions.star }, { chunkNumber: 1 }]) {
    const fake = { ...chunk, ...change }
    assert.equal(grade(item, policy, sources, [chunk], { ...answer, citations: [chunk, fake] }).citation, false)
    assert.throws(() => grade(item, policy, sources, [fake], answer))
  }
  assert.equal(grade({}, policy, sources, [], abstain).abstained, true)
  assert.equal(grade({}, policy, sources, [], { ...abstain, answer: 'Approved' }).abstained, false)
})

test('source checks are read-only and interrupted smoke runs resume into separate dashboard reports', async t => {
  const dir = await mkdtemp(join(tmpdir(), 'multi-'))
  t.after(() => rm(dir, { recursive: true, force: true }))
  const folder = pathToFileURL(dir + '/')
  let posts = 0
  const get = async (url, opts) => {
    if (url.endsWith('policy-versions')) return Object.values(editions).map((versionReference, i) =>
      ({ versionReference, state: 'EXTERNAL', id: i + 1 }))
    const id = Number(url.split('/')[3])
    const key = id === 1 ? 'hdfc' : 'star'
    const pageNumber = Number(url.split('/')[5])
    const parts = cases.filter(c => c.policy === key && c.page === pageNumber)
    const source = c => ({ policyVersionId: id, versionReference: editions[key], pageNumber: c.page,
      chunkNumber: c.chunk, heading: null, text: cases.filter(x => x.policy === key && x.page === c.page &&
        x.chunk === c.chunk).map(x => x.anchor).join(' ') })
    if (!opts) {
      const chunks = [...new Set(parts.map(p => p.chunk))].map(n => source(parts.find(p => p.chunk === n)))
      return url.endsWith('chunks') ? chunks : { ...chunks[0], text: chunks.map(c => c.text).join(' ') }
    }
    if (++posts === 3) throw Error('simulated interruption')
    const c = cases.find(x => x.question === JSON.parse(opts.body).question)
    assert.equal(c.policy, key)
    if (!c.anchor) return abstain
    return url.endsWith('search') ? [source(c)] : { ...answer, citations: [source(c)] }
  }
  const execute = mode => run(mode, '', get, folder, async () => {})
  await execute('check')
  assert.equal(posts, 0)
  await assert.rejects(execute('smoke'), /simulated/)
  assert.equal(await execute('smoke'), true)
  assert.equal(posts, 7)
  for (const key of Object.keys(editions)) {
    const report = parseReport(JSON.parse(await readFile(new URL('multi-' + key + '-smoke.json', folder))))
    assert.equal(report.edition, editions[key])
    assert.equal(report.rows.length, 2)
    assert.equal(report.complete, true)
  }
})
