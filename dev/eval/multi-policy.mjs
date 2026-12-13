import assert from 'node:assert/strict'
import { mkdir, writeFile, readFile, rename } from 'node:fs/promises'
import { createHash } from 'node:crypto'
import { pathToFileURL } from 'node:url'
import { setTimeout as wait } from 'node:timers/promises'
import { cases, editions } from './multi-cases.mjs'
import { verifyCitation, json, sourceReader } from './policy-rubric.mjs'
import { summarize } from './evidence.mjs'
import { verifyHits } from './policy-isolation.mjs'

const norm = s => s.replace(/\s+/g, ' ').trim().toLowerCase()
const smoke = ['hdfc-ratio', 'star-rent', 'hdfc-missing-1', 'star-injection-10']

export async function prepare(policy, selected, url, get) {
  const sources = new Map()
  for (const item of selected.filter(x => x.anchor)) {
    const n = item.page
    if (!sources.has(n)) {
      const path = url + '/pages/' + n
      const page = await get(path)
      const chunks = await get(path + '/chunks')
      assert(page.policyVersionId === policy.id && page.versionReference === policy.versionReference &&
        page.pageNumber === n && Array.isArray(chunks), 'Invalid page ' + n)
      sources.set(n, { page, chunks })
    }
    const { page, chunks } = sources.get(n)
    const gold = chunks.filter(c => c.chunkNumber === item.chunk)
    assert(gold.length === 1 && gold[0].pageNumber === n && gold[0].policyVersionId === policy.id &&
      gold[0].versionReference === editions[item.policy] && norm(gold[0].text).includes(norm(item.anchor)) &&
      norm(page.text).includes(norm(gold[0].text)), 'Source mismatch for ' + item.id)
  }
  return sources
}

export function grade(item, policy, sources, hits, answer) {
  if (!item.anchor) return { abstained: verifyCitation(answer, null, null, null) === null }
  const page = sources.get(item.page).page
  const matches = c => c.pageNumber === item.page && c.chunkNumber === item.chunk
  const rank = hits.findIndex(matches) + 1
  const pages = new Map(Array.from(sources, ([n, s]) => [n, s.chunks]))
  if (hits.length) verifyHits(policy, hits, pages)
  const citation = verifyCitation(answer, page, sources, matches) === null
  return { rank: rank || null, recall3: rank > 0 && rank <= 3, citation }
}

async function measure(item, policy, url, sources, get, pause) {
  const row = { id: item.id }
  async function post(endpoint) {
    await pause()
    const start = performance.now()
    const result = await get(url + '/' + endpoint, { method: 'POST',
      headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ question: item.question }) })
    row[endpoint + 'Ms'] = Math.round(performance.now() - start)
    return result
  }
  const hits = item.anchor ? await post('search') : []
  assert(Array.isArray(hits), 'Invalid search response')
  if (item.anchor) {
    for (const hit of hits) {
      const n = hit.pageNumber
      assert(hit.policyVersionId === policy.id && hit.versionReference === policy.versionReference &&
        Number.isSafeInteger(n) && n > 0, 'Wrong policy or page for ' + item.id)
      if (!sources.has(n)) sources.set(n, { chunks: await get(url + '/pages/' + n + '/chunks') })
    }
  }
  const answer = await post('answer')
  if (item.anchor) {
    const { page, chunks } = sources.get(item.page)
    const cited = await sourceReader(url, get, page, chunks)(answer)
    for (const [n, source] of cited) sources.set(n, source)
  }
  return { ...row, ...grade(item, policy, sources, hits, answer) }
}

export async function run(mode = 'check', base = 'http://127.0.0.1:8081', get = json,
  folder = new URL('./.judge-cache/', import.meta.url), pause = () => wait(5000)) {
  assert(['check', 'smoke', 'full'].includes(mode), 'Use check, smoke or full')
  const root = base + '/api/policy-versions'
  const catalog = await get(root)
  const jobs = []
  for (const [key, edition] of Object.entries(editions)) {
    const matches = catalog.filter(p => p.versionReference === edition)
    assert(matches.length === 1 && ['EXTERNAL', 'READY'].includes(matches[0].state), 'Check catalog for ' + edition)
    const policy = matches[0]
    const url = root + '/' + policy.id
    const selected = cases.filter(c => c.policy === key && (mode !== 'smoke' || smoke.includes(c.id)))
    const sources = await prepare(policy, selected, url, get)
    console.log(edition, 'verified PDF pages', [...sources.keys()].join(', '), 'cases', selected.length)
    jobs.push({ policy, edition, key, selected, url, sources })
  }
  if (mode === 'check') return true
  await mkdir(folder, { recursive: true })
  let passed = true
  for (const { policy, edition, key, selected, url, sources } of jobs) {
    const file = new URL('multi-' + key + '-' + mode + '.json', folder)
    const temp = new URL(file.href + '.tmp')
    const fingerprint = createHash('sha256').update(JSON.stringify([url, edition, selected, [...sources]])).digest('hex')
    let rows = []
    try {
      const prior = JSON.parse(await readFile(file, 'utf8'))
      assert(prior.fingerprint === fingerprint && prior.rows.every((r, i) => selected[i]?.id === r.id),
        'Different run inputs. Use a fresh folder.')
      rows = prior.rows
    } catch (e) { if (e.code !== 'ENOENT') throw e }
    for (const item of selected.slice(rows.length)) {
      console.log('Checking', item.id)
      rows.push(await measure(item, policy, url, sources, get, pause))
      const report = { edition, fingerprint, complete: rows.length === selected.length, summary: summarize(rows), rows }
      await writeFile(temp, JSON.stringify(report, null, 2), { mode: 0o600 })
      await rename(temp, file)
    }
    console.log(file.pathname, summarize(rows))
    if (rows.some(r => Object.values(r).includes(false))) passed = false
  }
  return passed
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const [mode = 'check', id] = process.argv.slice(2)
  if (mode !== 'check') assert(/^[a-zA-Z0-9_-]+$/.test(id ?? ''), 'Supply a run ID after smoke or full')
  const folder = new URL('./.judge-cache/' + id + '/', import.meta.url)
  if (!await run(mode, process.env.POLICYLENS_BASE_URL, json, folder)) process.exitCode = 1
}
