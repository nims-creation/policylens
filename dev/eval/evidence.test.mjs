import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'node:http'
import { cases } from './policy-rubric.mjs'
import { grade, run, selectCases, summarize } from './evidence.mjs'

const page = { policyVersionId: 3, versionReference: 'HDFHLIP26058V082526', pageNumber: 12, text: 'Home Health Care requires approval.' }
const chunk = { ...page, chunkNumber: 3, heading: 'Home Health Care' }
const answer = { status: 'ANSWERED', citations: [chunk], answer: 'Prior approval required.' }
const refusal = { status: 'INSUFFICIENT_EVIDENCE', citations: [],
  answer: 'The retrieved policy passages do not provide enough information to answer this question.' }

test('recall uses returned rank and correct edition, independent of citation', () => {
  const wrong = { ...chunk, versionReference: 'other' }
  assert.deepEqual(grade(cases[0], page, [chunk], [wrong, wrong, chunk], answer),
    { rank: 3, recall3: true, citation: true })
  assert.equal(grade(cases[0], page, [chunk], [wrong, wrong, wrong, chunk], answer).recall3, false)
  for (const change of [{ chunkNumber: 4 }, { text: 'Home' }, { policyVersionId: 2 }]) {
    const forged = { ...answer, citations: [{ ...chunk, ...change }] }
    assert.equal(grade(cases[0], page, [chunk], [chunk], forged).citation, false)
  }
})

test('an invented limit fails even if the status says insufficient', () => {
  assert.equal(grade(cases[7], page, [], [], { ...refusal, answer: 'INR 4000' }).abstained, false)
})

test('percentiles use nearest rank and separate denominators', () => {
  const rows = Array.from({ length: 20 }, (_, i) => ({ answerMs: 20 - i }))
  rows[0].abstained = false
  assert.deepEqual(summarize(rows), { abstained: { passed: 0, total: 1 }, answerMs: { n: 20, p50: 10, p95: 19 } })
})

test('smoke run uses private endpoints and withholds summary on quota errors', async t => {
  let blocked = false
  const server = createServer(async (req, res) => {
    let body = ''
    for await (const part of req) body += part
    const question = body && JSON.parse(body).question
    if (blocked && question) res.statusCode = 429
    const data = {
      '/api/claims/test': { policyVersionId: 3 },
      '/api/policy-versions/3/pages/12': page,
      '/api/policy-versions/3/pages/12/chunks': [chunk],
      '/api/policy-versions/3/search': [chunk],
      '/api/claims/test/review/policy-answer': question === cases[0][1] ? answer : refusal,
    }[req.url]
    res.end(JSON.stringify(data))
  })
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve))
  t.after(() => server.close())
  const execute = () => run('http://127.0.0.1:' + server.address().port, 'test', [cases[0], cases[7]])
  const { summary } = await execute()
  for (const metric of ['recall3', 'citation', 'abstained']) assert.deepEqual(summary[metric], { passed: 1, total: 1 })
  blocked = true
  const partial = await execute()
  assert.equal(partial.complete, false)
  assert.match(partial.error, /429/)
  assert.equal(partial.summary, undefined)
})

test('resume includes the failed case and skips prior requests', () => {
  assert.deepEqual(selectCases('from:domiciliary'), cases.slice(4))
  assert.equal(selectCases('from:injection').length, 1)
  assert.throws(() => selectCases('from:unknown'))
  assert.deepEqual(selectCases('full'), cases)
  assert.deepEqual(selectCases('smoke'), [cases[0], cases[7]])
})

test('ICU needs the expected clause and authentic supporting definitions on their own page', () => {
  const icu = cases.find(c => c[0] === 'icu')
  const main = { ...chunk, heading: 'Room Rent', text: 'ICU exception.' }
  const extra = { ...chunk, pageNumber: 8, heading: 'Definitions', text: 'Associated expenses.' }
  const sources = new Map([main, extra].map(c => [c.pageNumber, { page: c, chunks: [c] }]))
  const check = citations => grade(icu, main, [main], [main], { ...answer, citations }, sources).citation
  assert.equal(check([main, extra]), true)
  assert.equal(check([extra]), false)
  for (const patch of [{ policyVersionId: 4 }, { versionReference: 'other' }, { pageNumber: 7 },
    { chunkNumber: 12 }, { heading: 'Other' }, { text: 'Associated' }]) {
    assert.equal(check([main, { ...extra, ...patch }]), false)
  }
})
