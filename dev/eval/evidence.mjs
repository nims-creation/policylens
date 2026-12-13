import { apiFetch } from '../private-api.mjs'
import { pathToFileURL } from 'node:url'
import { setTimeout as wait } from 'node:timers/promises'
import { cases, checkEvidence, sourceReader } from './policy-rubric.mjs'

const edition = 'HDFHLIP26058V082526'
const refusal = 'The retrieved policy passages do not provide enough information to answer this question.'
const normalize = s => typeof s === 'string' ? s.trim().replace(/\s+/g, ' ').toLowerCase() : ''

function identical(a, b) {
  return a?.policyVersionId === b.policyVersionId && a.versionReference === b.versionReference &&
    a.pageNumber === b.pageNumber && a.chunkNumber === b.chunkNumber &&
    normalize(a.heading) === normalize(b.heading) && normalize(a.text) === normalize(b.text)
}

export function grade(item, page, chunks, hits, response, sources = new Map([[page.pageNumber, { page, chunks }]])) {
  const heading = item[3]
  if (!heading) return { abstained: checkEvidence(item, response, page) && response.answer === refusal }
  const gold = chunks.filter(c => normalize(c.heading).includes(normalize(heading)))
  if (gold.length !== 1) throw Error('Expected one reference chunk for ' + heading)
  const rank = hits.findIndex(hit => identical(hit, gold[0])) + 1
  return {
    rank: rank || null,
    recall3: rank > 0 && rank <= 3,
    citation: checkEvidence(item, response, page, sources) &&
      response.citations.some(c => identical(c, gold[0])),
  }
}

export function summarize(rows) {
  const summary = {}
  for (const metric of ['recall3', 'citation', 'abstained']) {
    const eligible = rows.filter(row => metric in row)
    if (eligible.length) summary[metric] = { passed: eligible.filter(r => r[metric]).length, total: eligible.length }
  }
  for (const metric of ['searchMs', 'answerMs']) {
    const times = rows.map(row => row[metric]).filter(Number.isFinite).sort((a,b) => a-b)
    const p = fraction => times[Math.ceil(times.length * fraction) - 1]
    if (times.length) summary[metric] = { n: times.length, p50: p(0.5), p95: p(0.95) }
  }
  return summary
}

export async function run(base, claim, selected, pause = 0) {
  const path = base + '/api/claims/' + encodeURIComponent(claim)
  async function json(url, question) {
    const response = await apiFetch(url, { signal: AbortSignal.timeout(90000), redirect: 'error',
      ...(question ? { method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ question }) } : {}) })
    if (!response.ok) throw Error('HTTP ' + response.status + ' from ' + url.split('/').pop())
    return response.json()
  }
  const { policyVersionId } = await json(path)
  const policy = base + '/api/policy-versions/' + policyVersionId
  const page = await json(policy + '/pages/12')
  const chunks = await json(policy + '/pages/12/chunks')
  if (page.policyVersionId !== policyVersionId || page.versionReference !== edition || page.pageNumber !== 12 ||
      !Array.isArray(chunks) || !chunks.length || chunks.some(c => c.versionReference !== edition ||
        c.policyVersionId !== policyVersionId || c.pageNumber !== 12 || !normalize(c.text) ||
        !normalize(page.text).includes(normalize(c.text)))) throw Error('Check Optima Secure page 12 and chunks')
  const read = sourceReader(policy, json, page, chunks)
  const rows = []
  for (const item of selected) {
    const [id, question,, heading] = item
    const row = { id }
    try {
      let hits = []
      if (heading) {
        const start = performance.now()
        hits = await json(policy + '/search', question)
        row.searchMs = Math.round(performance.now() - start)
        await wait(pause)
      }
      const start = performance.now()
      const answer = await json(path + '/review/policy-answer', question)
      row.answerMs = Math.round(performance.now() - start)
      rows.push({ ...row, ...grade(item, page, chunks, hits, answer, await read(answer)) })
      if (item !== selected.at(-1)) await wait(pause)
    } catch (error) {
      return { edition, complete: false, stoppedAt: id, error: error.message, rows }
    }
  }
  return { edition, complete: true, summary: summarize(rows), rows }
}

export function selectCases(mode) {
  if (mode === 'smoke') return [cases[0], cases[7]]
  if (mode === 'full') return cases
  const index = cases.findIndex(([id]) => mode === 'from:' + id)
  if (index < 0) throw Error('Expected smoke, full or from:<case-id>')
  return cases.slice(index)
}

if (import.meta.url === pathToFileURL(process.argv[1]).href) {
  const [claim, mode = 'smoke'] = process.argv.slice(2)
  if (!claim) throw Error('Usage: node dev/eval/evidence.mjs CLAIM_REFERENCE [smoke|full|from:<case-id>]')
  const selected = selectCases(mode)
  const report = await run(process.env.POLICYLENS_BASE_URL || 'http://127.0.0.1:8081', claim, selected, 5000)
  if (mode.startsWith('from:')) report.scope = { mode, selected: selected.length, total: cases.length }
  console.log(JSON.stringify(report, null, 2))
  if (!report.complete || report.rows.some(row => Object.values(row).includes(false))) process.exitCode = 1
}
