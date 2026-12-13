export const criteria = ['correctness', 'grounding', 'completeness', 'restraint']

function check(ok) {
  if (!ok) throw Error('Invalid or inconsistent report. Choose a judge or evidence JSON report.')
}

function label(s, limit = 140) {
  check(typeof s === 'string' && s.trim() && s.length <= limit)
  return s
}

const bool = x => typeof x === 'boolean'
const duration = x => Number.isSafeInteger(x) && x >= 0

function evidenceRow({ id, answerMs, searchMs, rank, recall3, citation, abstained }) {
  check(duration(answerMs))
  if (bool(abstained)) {
    check(recall3 === undefined && citation === undefined && searchMs === undefined)
    return { id, answerMs, abstained }
  }
  check(duration(searchMs) && bool(citation) && (rank === null || (duration(rank) && rank > 0)))
  check(recall3 === (rank !== null && rank <= 3))
  return { id, answerMs, searchMs, rank, recall3, citation }
}

function judgeRow(row, models, version) {
  const { id, evidencePass, issue = null } = row
  check(bool(evidencePass) && Object.keys(row.grades).length === models.length)
  if (issue !== null) label(issue)
  if (version === 2) check(evidencePass === (issue === null))
  let disagreement = false
  const grades = Object.fromEntries(models.map(model => {
    check(Object.hasOwn(row.grades, model))
    const g = row.grades[model]
    const scores = criteria.map(key => {
      check([0, 1, 2].includes(g[key]))
      return [key, g[key]]
    })
    const total = scores.reduce((sum, [, n]) => sum + n, 0)
    const meetsRubric = total >= 7 && g.grounding === 2 && g.restraint === 2
    check(total === g.total && g.passed === (evidencePass && meetsRubric))
    if (meetsRubric !== evidencePass) disagreement = true
    return [model, { ...Object.fromEntries(scores), reason: label(g.reason, 5000), total, passed: g.passed }]
  }))
  if (version === 2) check(disagreement === row.disagreement)
  return { id, evidencePass, issue, disagreement, grades }
}

export function stats(rows, model) {
  const grades = rows.map(r => r.grades[model])
  return {
    passed: grades.filter(g => g.passed).length,
    meanOutOf8: grades.reduce((sum, g) => sum + g.total, 0) / grades.length,
  }
}

export function latency(rows, field) {
  const times = rows.map(r => r[field]).filter(duration).sort((a, b) => a - b)
  const percentile = p => times[Math.ceil(times.length * p) - 1]
  return { n: times.length, p50: percentile(.5), p95: percentile(.95) }
}

// Keep only report fields. Never forward arbitrary file metadata or raw claim answers.
export function parseReport(data) {
  const { rows, runId, mode, scope, rubricVersion, tested, summary } = data
  check(Array.isArray(rows) && rows.length > 0 && rows.length <= 500)
  const ids = new Set(rows.map(r => label(r.id)))
  check(ids.size === rows.length)
  if (bool(data.complete)) {
    return { edition: label(data.edition), complete: data.complete, rows: rows.map(evidenceRow) }
  }
  check(['local', 'both', 'replay'].includes(mode) && ['smoke', 'full'].includes(scope))
  check([1, 2].includes(rubricVersion) && tested === rows.length)
  const models = Object.keys(summary).map(m => label(m))
  check(models.length === (mode === 'both' ? 2 : 1))
  const clean = rows.map(row => judgeRow(row, models, rubricVersion))
  const totals = Object.fromEntries(models.map(m => {
    const s = stats(clean, m)
    check(summary[m].passed === s.passed && summary[m].meanOutOf8 === s.meanOutOf8)
    return [m, s]
  }))
  const reviews = (data.reviews ?? []).map(({ id, verdict, note }) => {
    check(ids.has(id) && ['Pass', 'Fail'].includes(verdict))
    return { id, verdict, note: label(note, 500) }
  })
  check(new Set(reviews.map(r => r.id)).size === reviews.length)
  return { runId: label(runId), mode, scope, rubricVersion, tested, summary: totals, rows: clean, reviews }
}
