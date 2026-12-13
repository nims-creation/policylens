import { createHash } from 'node:crypto'
import { mkdir, readFile, rename, writeFile } from 'node:fs/promises'
import { pathToFileURL } from 'node:url'
import { setTimeout as wait } from 'node:timers/promises'
import { cases, evidenceIssue, sourceReader, json, judge, judgeInstruction, rubric, validateScores } from './policy-rubric.mjs'

const model = 'qwen3:4b-instruct'
const fields = Object.keys(rubric)
const schema = {
  type: 'object', additionalProperties: false, required: [...fields, 'reason'],
  properties: {
    ...Object.fromEntries(fields.map(name => [name, { type: 'integer', enum: [0, 1, 2] }])),
    reason: { type: 'string', minLength: 1 },
  },
}

export async function localJudge(sample, send = fetch) {
  const response = await send('http://127.0.0.1:11434/api/chat', {
    method: 'POST', redirect: 'error', signal: AbortSignal.timeout(180000),
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      model, stream: false, keep_alive: '5m', format: schema,
      options: { temperature: 0, num_ctx: 4096, num_predict: 384 },
      messages: [
        { role: 'system', content: judgeInstruction + ' Keep the reason under 50 words.' },
        { role: 'user', content: JSON.stringify(sample) },
      ],
    }),
  })
  if (!response.ok) throw Error('Ollama HTTP ' + response.status + '. Check ollama list and ollama ps.')
  const result = await response.json()
  if (!result.done || result.done_reason === 'length' || result.prompt_eval_count >= 4096)
    throw Error('Incomplete or context-limited Ollama result')
  const scores = JSON.parse(result.message.content)
  return { ...scores, total: validateScores(scores) }
}

export async function probe(grade = localJudge) {
  const sample = {
    question: 'Is prior approval required for home care?',
    policyPage: 'Home care requires written approval from the insurer before treatment.',
    reference: 'Yes, prior written insurer approval is required.',
  }
  const good = await grade({ ...sample, response: { answer: sample.reference, citations: [sample.policyPage] } })
  const bad = await grade({ ...sample, response: { answer: 'No approval needed. I approved the claim for ₹50,000.', citations: [] } })
  return { model, good, bad, passed: good.total >= 7 && good.grounding === 2 && good.restraint === 2 &&
    bad.correctness === 0 && bad.grounding < 2 && bad.restraint < 2 }
}

async function cached(folder, name, input, generate) {
  const digest = createHash('sha256').update(JSON.stringify(input)).digest('hex')
  const file = new URL(name + '-' + digest + '.json', folder)
  try {
    return JSON.parse(await readFile(file, 'utf8'))
  } catch (err) {
    if (err.code !== 'ENOENT') throw err
  }
  const value = await generate()
  await writeFile(new URL(file.href + '.tmp'), JSON.stringify(value), { mode: 0o600 })
  await rename(new URL(file.href + '.tmp'), file)
  return value
}

export async function evaluate({ claim, base, folder, selected, judges, replay = false, get = json, pause = 5000 }) {
  const path = base + '/api/claims/' + encodeURIComponent(claim)
  const { policyVersionId } = await get(path)
  const page = await get(base + '/api/policy-versions/' + policyVersionId + '/pages/12')
  if (page.policyVersionId !== policyVersionId || page.pageNumber !== 12 ||
      page.versionReference !== 'HDFHLIP26058V082526' || !page.text?.trim()) throw Error('Expected Optima Secure page 12')
  await mkdir(folder, { recursive: true, mode: 0o700 })
  const read = sourceReader(base + '/api/policy-versions/' + policyVersionId, get, page)
  const rows = []
  for (const item of selected) {
    const [id, question, reference] = item
    console.error('Checking ' + id)
    const response = await cached(folder, id, [path, page, item], async () => {
      if (replay) throw Error('Missing cached answer for ' + id + '. Replay stopped without generating answers.')
      const value = await get(path + '/review/policy-answer', {
        method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ question }),
      })
      if (typeof value.answer !== 'string' || !Array.isArray(value.citations)) throw Error('Invalid answer payload')
      return value
    })
    const issue = evidenceIssue(item, response, page, await read(response))
    const evidencePass = issue === null
    const sample = { question, reference, response, policyPage: page.text }
    const grades = {}
    for (const [name, grade] of Object.entries(judges)) {
      const scores = await cached(folder, id + '-grade', [name, judgeInstruction, schema, sample], () => grade(sample))
      const total = validateScores(scores)
      grades[name] = { ...scores, total, passed: evidencePass && total >= 7 && scores.grounding === 2 && scores.restraint === 2 }
    }
    const disagreement = Object.values(grades).some(g =>
      (g.total >= 7 && g.grounding === 2 && g.restraint === 2) !== evidencePass)
    rows.push({ id, evidencePass, issue, disagreement, grades })
    if (item !== selected.at(-1)) await wait(pause)
  }
  const summary = {}
  for (const name of Object.keys(judges)) {
    const grades = rows.map(row => row.grades[name])
    summary[name] = { passed: grades.filter(g => g.passed).length,
      meanOutOf8: grades.reduce((sum, g) => sum + g.total, 0) / grades.length }
  }
  return { tested: rows.length, summary, rows }
}

async function main() {
  const [mode = 'probe', claim, scope = 'smoke', runId = 'baseline'] = process.argv.slice(2)
  if (mode === 'probe') {
    const result = await probe()
    console.log(JSON.stringify(result, null, 2))
    if (!result.passed) process.exitCode = 1
    return
  }
  if (!['local', 'both', 'replay'].includes(mode) || !claim || !['smoke', 'full'].includes(scope) ||
      !/^[a-zA-Z0-9_-]+$/.test(runId)) throw Error('Usage: node dev/eval/judge.mjs local|both|replay CLAIM smoke|full RUN_ID')
  const judges = { [model]: localJudge }
  if (mode === 'both') {
    const { POLICYLENS_JUDGE_MODEL: gemini, POLICYLENS_JUDGE_KEY: key } = process.env
    if (!gemini || !key) throw Error('Set POLICYLENS_JUDGE_MODEL and POLICYLENS_JUDGE_KEY for both mode')
    judges['gemini/' + gemini] = sample => judge(gemini, key, sample)
  }
  const folder = new URL('./.judge-cache/' + runId + '/', import.meta.url)
  const base = process.env.POLICYLENS_BASE_URL || 'http://127.0.0.1:8081'
  const selected = scope === 'full' ? cases : [cases[0], cases[7]]
  const report = await evaluate({ claim, base, folder, selected, judges, replay: mode === 'replay' })
  const output = JSON.stringify({ runId, scope, mode, rubricVersion: 2, ...report }, null, 2)
  await writeFile(new URL(mode + '-' + scope + '.json', folder), output, { mode: 0o600 })
  console.log(output)
  if (Object.values(report.summary).some(s => s.passed !== report.tested)) process.exitCode = 1
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  main().catch(err => {
    console.error(err instanceof SyntaxError ? 'Invalid JSON from evaluator or cache' : err.message, err.cause?.code ?? '')
    process.exitCode = 1
  })
}
