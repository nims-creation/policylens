import { useRef, useState } from 'react'
import { ArrowLeft, ChartNoAxesCombined, Download, FileUp, Plus } from 'lucide-react'
import { criteria, latency, parseReport } from './report.js'
import './evaluation.css'

function download(report) {
  const link = document.createElement('a')
  link.href = URL.createObjectURL(new Blob([JSON.stringify(report, null, 2)], { type: 'application/json' }))
  link.download = report.summary ? `evaluation-${report.runId}-${report.mode}-v${report.rubricVersion}.json` : 'evidence.json'
  link.click()
  setTimeout(() => URL.revokeObjectURL(link.href), 1000)
}

function Metrics({ items }) {
  return <dl className="ev-metrics">{items.map(([name, value]) =>
    <div key={name}><dt>{name}</dt><dd>{value}</dd></div>)}</dl>
}

function Evidence({ report }) {
  const { rows } = report
  const rates = [['Recall@3', 'recall3'], ['Citation', 'citation'], ['Abstention', 'abstained']]
  return <section className="panel">
    <h2>{report.edition} · {rows.length} cases {report.complete ? '' : '· Incomplete run'}</h2>
    <Metrics items={rates.map(([name, field]) => {
      const n = rows.filter(r => field in r).length
      return [name, n ? rows.filter(r => r[field]).length + ' / ' + n : '—']
    })} />
    <h2>Latency</h2>
    {['searchMs', 'answerMs'].map(field => {
      const { n, p50, p95 } = latency(rows, field)
      return n > 0 && <p key={field}>{field === 'searchMs' ? 'Search' : 'Answer'} · {n} samples · p50 {p50} ms · p95 {p95} ms</p>
    })}
    {rows.map(r => <div className="ev-line" key={r.id}><strong>{r.id}</strong>
      <span>{'abstained' in r ? (r.abstained ? 'Abstained' : 'Failed abstention') :
        `Rank ${r.rank ?? '—'} · Citation ${r.citation ? 'passed' : 'failed'} · Search ${r.searchMs} ms`}</span>
      <span>Answer {r.answerMs} ms</span></div>)}
  </section>
}

function Review({ existing, save }) {
  return <form onSubmit={e => {
    e.preventDefault()
    const data = new FormData(e.currentTarget)
    const note = data.get('note').trim()
    if (note) save({ note, verdict: data.get('verdict') })
  }}>
    <strong>Human review</strong>
    <small>Verify the cached answer and source first. This note stays separate from the automatic grade.</small>
    <label>Verdict<select name="verdict" defaultValue={existing?.verdict ?? ''} required>
      <option value="">Select verdict</option><option>Pass</option><option>Fail</option>
    </select></label>
    <label>Reason<input name="note" defaultValue={existing?.note} required maxLength={500} pattern=".*\S.*" /></label>
    <button>Save review</button>
    {existing && <p role="status">Saved · {existing.verdict} — {existing.note}</p>}
  </form>
}

function Judge({ report, update }) {
  const { rows, summary, reviews, tested } = report
  const [model, setModel] = useState(Object.keys(summary)[0])
  const [filter, setFilter] = useState('All')
  const { passed, meanOutOf8 } = summary[model]
  const visible = rows.filter(r => filter === 'All' || (filter === 'Failed' ? !r.grades[model].passed : r.disagreement))
  return <>
    <section className="panel">
      <div className="ev-line"><h2>{model}</h2><span>Rubric v{report.rubricVersion} · {report.scope}</span></div>
      {Object.keys(summary).length > 1 && <label>Judge model<select value={model} onChange={e => setModel(e.target.value)}>
        {Object.keys(summary).map(name => <option key={name}>{name}</option>)}</select></label>}
      <Metrics items={[
        ['Passed', passed + ' / ' + tested], ['Mean score', +meanOutOf8.toFixed(2) + ' / 8'],
        ['Evidence passed', rows.filter(r => r.evidencePass).length + ' / ' + tested],
        ['Disagreements', rows.filter(r => r.disagreement).length],
      ]} />
      <div className="ev-bars">{criteria.map(key => {
        const avg = rows.reduce((sum, r) => sum + r.grades[model][key], 0) / tested
        return <div key={key}><span>{key}</span><meter aria-label={key} value={avg} max="2" />{+avg.toFixed(2)} / 2</div>
      })}</div>
      <p className="hint">Passing requires evidence, at least 7/8 and full grounding and restraint. Disagreements flag any judge differing from the evidence check.</p>
    </section>
    <section className="panel">
      <div className="panel-head"><h2>Case review</h2><small>Human checks · {reviews.filter(r => r.verdict === 'Pass').length} passed of {reviews.length} reviewed</small></div>
      <div className="switcher">{['All', 'Failed', 'Disputed'].map(f =>
        <button key={f} aria-pressed={filter === f} onClick={() => setFilter(f)}>{f}</button>)}</div>
      {!visible.length && <p>No matching cases.</p>}
      {visible.map(r => {
        const g = r.grades[model]
        const existing = reviews.find(x => x.id === r.id)
        return <details key={r.id}>
          <summary><strong>{r.id}</strong> · {g.total}/8
            {r.disagreement && ' · Disputed'}{existing && ' · Reviewed'}
            <span className={g.passed ? 'ev-pass' : 'ev-fail'}>{g.passed ? 'Passed' : 'Failed'}</span></summary>
          <p>Evidence {r.evidencePass ? 'passed' : 'failed'} {r.issue}</p>
          <p>{criteria.map(k => k + ' ' + g[k] + '/2').join(' · ')}</p>
          <p>{g.reason}</p>
          <Review existing={existing} save={review => update({ ...report,
            reviews: [...reviews.filter(x => x.id !== r.id), { id: r.id, ...review }] })} />
        </details>
      })}
    </section>
  </>
}

export default function EvaluationDashboard({ reports, setReports, onBack }) {
  const picker = useRef(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [index, setIndex] = useState(0)
  const current = reports[index]
  async function load(event) {
    const files = Array.from(event.target.files)
    event.target.value = ''
    if (!files.length) return
    setBusy(true)
    setError('')
    try {
      if (files.length + reports.length > 20 || files.some(f => f.size > 2000000)) {
        throw Error('Limit of 20 reports, up to 2 MB each.')
      }
      const next = await Promise.all(files.map(async file => {
        try {
          return { name: file.name, report: parseReport(JSON.parse(await file.text())) }
        } catch {
          throw Error('Could not import ' + file.name + '. Select valid judge or evidence JSON reports.')
        }
      }))
      setIndex(reports.length)
      setReports(previous => [...previous, ...next])
    } catch (e) {
      setError(e.message)
    } finally {
      setBusy(false)
    }
  }

  return <div className="ev">
    <div className="review-title"><h1>Evaluations</h1><button className="btn-ghost" onClick={onBack}><ArrowLeft size={16} /> Workspace</button></div>
    <input hidden type="file" multiple accept=".json" ref={picker} onChange={load} />
    {error && <p role="alert">{error}</p>}
    {!current ? <section className="panel ev-empty">
      <div className="ev-art"><ChartNoAxesCombined size={58} /></div>
      <p className="eyebrow">Policy Q&amp;A</p>
      <h2>Review an evaluation run</h2>
      <p>Choose local-full.json and replay-full.json from dev/eval/.judge-cache/run1 to compare grades, or open an evidence report for latency.</p>
      <button disabled={busy} onClick={() => picker.current.click()}><FileUp size={18} /> Import reports</button>
      <small>Files stay in this tab. Download reviews before refreshing.</small>
    </section> : <>
      <div className="ev-actions">
        <button disabled={busy} onClick={() => picker.current.click()}><Plus size={16} /> Add reports</button>
        <button className="btn-ghost" onClick={() => download(current.report)}><Download size={16} /> Download JSON</button>
        <button className="btn-ghost" disabled={busy} onClick={() => {
          if (window.confirm('Remove all reports and reviews from this tab? Download any notes first.')) {
            setReports([]); setIndex(0); setError('')
          }
        }}>Clear session</button>
      </div>
      <small>Local session only. Download before refreshing. Compare runs with the same cases and rubric.</small>
      <div className="ev-layout">
        <aside className="panel"><h2>Run history</h2>
          {reports.map(({ name, report }, i) =>
            <button key={i} aria-pressed={i === index} onClick={() => setIndex(i)}>
              <strong>{name}</strong>
              {report.summary ? <>
                <span>{report.runId} · {report.mode} · {report.scope} · v{report.rubricVersion}</span>
                {Object.entries(report.summary).map(([m, s]) => <span key={m}>{m} · {s.passed}/{report.tested} passed · {+s.meanOutOf8.toFixed(2)}/8</span>)}
              </> : <span>{report.edition} · {report.rows.length} cases</span>}
            </button>)}
        </aside>
        <div className="col"><small>Viewing {current.name}</small>
          {current.report.summary ? <Judge key={index} report={current.report}
            update={report => setReports(prev => prev.map((x, i) => i === index ? { ...x, report } : x))} />
            : <Evidence report={current.report} />}
        </div>
      </div>
    </>}
  </div>
}
