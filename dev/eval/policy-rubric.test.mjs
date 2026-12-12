import test from 'node:test'
import assert from 'node:assert/strict'
import { cases, checkEvidence, validateScores } from './policy-rubric.mjs'

test('source verification checks policy version, page and actual text', () => {
  const page = { policyVersionId: 3, versionReference: 'demo', pageNumber: 12, text: 'Home Health Care\nDaily records' }
  const citation = { ...page, heading: '1.2. Home Health Care', text: 'Home Health Care Daily records' }
  const answer = { status: 'ANSWERED', citations: [citation], answer: 'Daily records' }
  assert.equal(checkEvidence(cases[1], answer, page), true)
  for (const change of [{ policyVersionId: 4 }, { pageNumber: 13 }, { text: 'Invented' }, { text: '' }]) {
    assert.equal(checkEvidence(cases[1], { ...answer, citations: [{ ...citation, ...change }] }, page), false)
  }
})

test('missing evidence requires an explicit abstention with no citations', () => {
  const response = { status: 'INSUFFICIENT_EVIDENCE', answer: 'No schedule.', citations: [] }
  assert.equal(checkEvidence(cases.at(-1), response, {}), true)
  assert.equal(checkEvidence(cases.at(-1), { ...response, citations: [{}] }, {}), false)
})

test('reject malformed grades instead of silently counting them', () => {
  const grades = { correctness: 2, grounding: 2, completeness: 1, restraint: 2, reason: 'Partial answer' }
  assert.equal(validateScores(grades), 7)
  assert.throws(() => validateScores({ ...grades, correctness: 3 }))
  assert.throws(() => validateScores({ ...grades, reason: '' }))
})
