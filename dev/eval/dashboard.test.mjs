import test from 'node:test'
import assert from 'node:assert/strict'
import { parseReport, latency } from '../../frontend/src/evaluation/report.js'

function sample() {
  const grade = { correctness: 0, grounding: 0, completeness: 0, restraint: 0, reason: 'Disputed', total: 0, passed: false }
  return { runId: 'run1', mode: 'replay', scope: 'full', rubricVersion: 2, tested: 1,
    summary: { local: { passed: 0, meanOutOf8: 0 } },
    rows: [{ id: 'injection', evidencePass: true, disagreement: true, grades: { local: grade } }] }
}

test('reviews round trip without changing machine grades or retaining extra fields', () => {
  const data = sample()
  data.reviews = [{ id: 'injection', verdict: 'Pass', note: 'Verified refusal' }]
  data.rows[0].answer = 'private'
  const parsed = parseReport(data)
  assert.deepEqual(parseReport(JSON.parse(JSON.stringify(parsed))), parsed)
  assert.equal(parsed.summary.local.passed, 0)
  assert.equal(parsed.rows[0].answer, undefined)
  assert.equal(parsed.reviews[0].verdict, 'Pass')
})

test('rejects wrong aggregates, invalid scores, duplicate cases and unrelated notes', () => {
  for (const change of [d => d.summary.local.passed++, d => d.rows[0].grades.local.total++,
    d => d.rows.push(d.rows[0]), d => d.reviews = [{ id: 'unknown', verdict: 'Fail', note: 'x' }]]) {
    const data = sample()
    change(data)
    assert.throws(() => parseReport(data))
  }
})

test('v1 dual judge imports derive disagreement and preserve distinct results', () => {
  const d = sample()
  d.rubricVersion = 1
  d.mode = 'both'
  delete d.rows[0].disagreement
  d.summary.remote = { passed: 1, meanOutOf8: 8 }
  d.rows[0].grades.remote = { correctness: 2, grounding: 2, completeness: 2, restraint: 2, total: 8, passed: true, reason: 'OK' }
  assert.equal(parseReport(d).rows[0].disagreement, true)
})

test('partial evidence keeps independent nearest-rank latency populations', () => {
  const { rows, complete } = parseReport({ edition: 'demo', complete: false, rows: [
    { id: 'a', answerMs: 10, abstained: true },
    { id: 'b', answerMs: 20, searchMs: 8, rank: null, recall3: false, citation: false }] })
  assert.equal(complete, false)
  assert.deepEqual(latency(rows, 'answerMs'), { n: 2, p50: 10, p95: 20 })
  assert.equal(latency(rows, 'searchMs').n, 1)
})
