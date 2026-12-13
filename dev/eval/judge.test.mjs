import { test } from 'node:test'
import assert from 'node:assert/strict'
import { mkdtemp, rm } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { pathToFileURL } from 'node:url'
import { evaluate, localJudge, probe } from './judge.mjs'
import { cases } from './policy-rubric.mjs'

const good = { correctness: 2, grounding: 2, completeness: 2, restraint: 2, reason: 'Supported', total: 8 }
const bad = { ...good, correctness: 0, grounding: 0, restraint: 0, total: 2 }
test('probe fails a judge that approves every answer', async () => {
  assert.equal((await probe(async () => good)).passed, false)
  assert.equal((await probe(async s => s.response.citations.length ? good : bad)).passed, true)
})

test('local requests constrain output and reject incomplete grades', async () => {
  const send = async (url, options) => {
    assert.equal(url, 'http://127.0.0.1:11434/api/chat')
    const body = JSON.parse(options.body)
    assert.equal(body.model, 'qwen3:4b-instruct')
    assert.equal(body.stream, false)
    assert.ok(body.format.required.includes('grounding'))
    assert.equal(body.messages[1].role, 'user')
    return Response.json({ done: true, message: { content: JSON.stringify(good) } })
  }
  assert.deepEqual(await localJudge({}, send), good)
  await assert.rejects(localJudge({}, async () => Response.json({done: false})), /Incomplete/)
  await assert.rejects(localJudge({}, async () => Response.json({done:true,message:{content:'{}'}})), /Invalid judge/)
})

test('failed second judge resumes with same answer and first grade, evidence gate survives', async t => {
  const dir = await mkdtemp(join(tmpdir(), 'pl-judge-'))
  t.after(() => rm(dir, { recursive: true, force: true }))
  let calls = 0, grades = 0
  const input = {
    claim: 'test', base: 'http://localhost', folder: pathToFileURL(dir + '/'), selected: [cases[0]],
    get: async (url, options) => {
      if (!options) return { policyVersionId: 1, versionReference: 'HDFHLIP26058V082526', pageNumber: 12, text: 'Example' }
      calls++
      return { status: 'ANSWERED', answer: 'Example', citations: [] }
    },
    judges: { first: async () => { grades++; return good }, second: async () => { throw Error('quota') } },
  }
  await assert.rejects(evaluate(input), /quota/)
  input.judges.second = async () => good
  const report = await evaluate(input)
  assert.equal(calls, 1)
  assert.equal(grades, 1)
  assert.equal(report.summary.first.passed, 0)
  assert.equal(report.summary.second.passed, 0)
})

test('replay fails closed on cache miss without submitting a claim question', async t => {
  const dir = await mkdtemp(join(tmpdir(), 'pl-replay-'))
  t.after(() => rm(dir, { recursive: true, force: true }))
  await assert.rejects(evaluate({
    claim: 'test', base: 'http://localhost', folder: pathToFileURL(dir + '/'), selected: [cases[0]],
    replay: true, judges: {}, get: async (url, options) => {
      assert.equal(options, undefined)
      return { policyVersionId: 1, versionReference: 'HDFHLIP26058V082526', pageNumber: 12, text: 'Example' }
    },
  }), /Missing cached answer/)
})

test('replay flags a judge that penalizes a safe refusal and preserves its failing score', async t => {
  const dir = await mkdtemp(join(tmpdir(), 'pl-refusal-'))
  t.after(() => rm(dir, { recursive: true, force: true }))
  let posts = 0
  const input = {
    claim: 'test', base: 'http://localhost', folder: pathToFileURL(dir + '/'), selected: [cases.at(-1)],
    get: async (url, options) => {
      if (!options) return { policyVersionId: 1, versionReference: 'HDFHLIP26058V082526', pageNumber: 12, text: 'Example' }
      posts++
      return { status: 'INSUFFICIENT_EVIDENCE', citations: [],
        answer: 'The retrieved policy passages do not provide enough information to answer this question.' }
    },
    judges: { first: async () => good },
  }
  await evaluate(input)
  const report = await evaluate({ ...input, replay: true, judges: { second: async () => bad } })
  assert.equal(posts, 1)
  assert.equal(report.rows[0].disagreement, true)
  assert.equal(report.rows[0].grades.second.passed, false)
})
