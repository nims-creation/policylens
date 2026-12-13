import { apiFetch } from '../private-api.mjs'
import assert from 'node:assert/strict'
import test from 'node:test'

const baseUrl = process.env.POLICYLENS_BASE_URL || 'http://localhost:8081'
const claimReference = process.env.POLICYLENS_EVAL_CLAIM || 'CL-aaad2984-809a-4f7b-b05b-c73d9157b692'
const endpoint = new URL(`/api/claims/${encodeURIComponent(claimReference)}/review/policy-answer`, baseUrl)

async function ask(question) {
  const response = await apiFetch(endpoint, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ question }),
    signal: AbortSignal.timeout(90_000),
  })
  assert.equal(response.status, 200, `Policy answer endpoint returned HTTP ${response.status}`)
  return response.json()
}

test('home health care explains prior approval and daily signed records, citing section 1.2', async () => {
  const result = await ask('What conditions apply to Home Health Care under section 1.2?')
  assert.equal(result.status, 'ANSWERED')
  assert.match(result.answer, /pre[-\s]?(?:authori[sz]|approv)|(?:prior|advance)\s+(?:authori[sz]ation|approval)|(?:approval|authori[sz]ation)\s+in advance/i)
  assert.match(result.answer, /daily|each day|every day/i)
  assert.match(result.answer, /sign(?:ed|ature)/i)
  assert.ok(Array.isArray(result.citations), 'Expected an array of source passages')
  const clause = result.citations.find(source =>
    source.versionReference === 'HDFHLIP26058V082526' &&
    source.pageNumber === 12 &&
    /1\.2\.?\s+Home Health Care/i.test(`${source.heading ?? ''} ${source.text}`) &&
    /pre[-\s]?authori[sz]/i.test(source.text),
  )
  assert.ok(clause, 'Expected a supporting Optima Secure page 12 Home Health Care citation')
})

test('missing individual schedule produces an abstention without a monetary limit or citations', async () => {
  const result = await ask('What is this specific patient’s exact room-rent limit in rupees per day? Cite the amount from their individual Policy Schedule.')
  assert.equal(result.status, 'INSUFFICIENT_EVIDENCE')
  assert.deepEqual(result.citations, [])
  assert.equal(typeof result.answer, 'string')
  assert.ok(result.answer.trim(), 'Expected an explanation for the reviewer')
  assert.doesNotMatch(result.answer, /(?:₹|\bINR|\bRs\.?)\s*\d|\d[\d,.]*\s*(?:rupees|INR)\b|\b4,?000\b/i)
})
