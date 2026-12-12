import { useState } from 'react'
import { ArrowLeft, FileText, RefreshCw, Upload } from 'lucide-react'
import { formatBytes, formatDateTime, request } from '../api.js'
import { catalogUrl, isIndexing, usePolicyCatalog } from '../usePolicyCatalog.js'
import './policy.css'

const states = {
  EXTERNAL: 'Bundled PDF', READY: 'Indexed', QUEUED: 'Queued',
  RUNNING: 'Indexing', RETRY_WAIT: 'Retry scheduled', FAILED: 'Indexing failed',
}

function ImportForm({ insurers, busy, run }) {
  const [file, setFile] = useState(null)
  const [warning, setWarning] = useState('')

  function choose(files) {
    const pdf = files[0]
    const problem = files.length !== 1 || !/\.pdf$/i.test(pdf.name)
      ? 'Choose one PDF file.'
      : !pdf.size || pdf.size > 10 * 1024 * 1024 ? 'Choose a nonempty PDF up to 10 MiB.' : ''
    setWarning(problem)
    setFile(problem ? null : pdf)
  }

  async function upload(event) {
    event.preventDefault()
    if (!file || busy) return
    const form = event.currentTarget
    const query = new URLSearchParams()
    for (const [name, value] of new FormData(form)) query.set(name, value.trim())
    const body = new FormData()
    body.append('file', file)
    if (await run('upload', '?' + query, { method: 'POST', body })) {
      form.reset()
      setFile(null)
    }
  }

  return (
    <form className="panel edition-form" onSubmit={upload}>
      <h2>Import policy wording</h2>
      <fieldset disabled={!!busy}>
        <label>Insurer
          <input list="insurers" name="insurerName" placeholder="Select or enter an insurer" required pattern=".*\S.*" maxLength={255} />
          <datalist id="insurers">{insurers.map(name => <option key={name} value={name} />)}</datalist>
        </label>
        <label>Product name<input name="productName" placeholder="Hospital Cover" required pattern=".*\S.*" maxLength={255} /></label>
        <label>Version reference<input name="versionReference" placeholder="UIN or edition code" required pattern=".*\S.*" maxLength={255} /></label>
        <label className="pdf-drop" onDragOver={e => e.preventDefault()} onDrop={e => {
          e.preventDefault()
          if (!busy) choose(e.dataTransfer.files)
        }}>
          <Upload size={24} />
          {file ? file.name : 'Drop PDF or browse'}
          <small>{file ? formatBytes(file.size) : 'Unlocked text PDF · 10 MiB · 500 pages max'}</small>
          <input aria-label="Policy PDF" type="file" accept=".pdf,application/pdf" onChange={e => {
            choose(e.target.files)
            e.target.value = ''
          }} />
        </label>
        {warning && <p role="alert">{warning}</p>}
        <small>Indexing sends text to the embedding provider and uses quota. Use approved policy wording only. Exclude patient records.</small>
        <button disabled={!file}>{busy === 'upload' ? 'Uploading…' : 'Upload and index'}</button>
      </fieldset>
    </form>
  )
}

function Edition({ item, run, busy }) {
  const { id, active, state, productName, versionReference, insurerName } = item
  function act(action) {
    if (action === 'index' && !window.confirm('Index the entire PDF? This uses embedding quota and deactivates this edition until you activate it again.')) return
    const toggle = action === 'active'
    run(id, '/' + id + '/' + action + (toggle ? '?active=' + !active : ''), { method: toggle ? 'PUT' : 'POST' })
  }
  return (
    <article className="edition">
      <div className="edition-heading">
        <span className="edition-icon"><FileText size={22} /></span>
        <div><small>{insurerName}</small><h3>{productName}</h3></div>
        <strong className={active ? 'available' : ''}>{active ? 'Active' : 'Inactive'}</strong>
      </div>
      <p className="mono">{versionReference} · ID {id}</p>
      <p>{states[state] ?? state}{item.totalPages != null && (
        <> · {item.completedPages}/{item.totalPages} pages · {item.indexedChunks} chunks · {item.skippedPages} skipped</>
      )}</p>
      {isIndexing(item) && item.totalPages > 0 && <progress aria-label={productName} value={item.completedPages} max={item.totalPages} />}
      {state === 'RETRY_WAIT' && <p>Next attempt {formatDateTime(item.nextAttempt)}</p>}
      {item.lastError && <p className="job-error">{item.lastError}</p>}
      <div className="edition-actions">
        {['EXTERNAL', 'READY'].includes(state) && <button disabled={!!busy} onClick={() => act('active')}>{active ? 'Deactivate' : 'Activate'}</button>}
        {state === 'EXTERNAL' && <button disabled={!!busy} className="btn-ghost" onClick={() => act('index')}>Index full PDF</button>}
        {state === 'FAILED' && <button disabled={!!busy} onClick={() => act('retry')}>Retry indexing</button>}
        {busy === id && <span role="status">Updating…</span>}
      </div>
    </article>
  )
}

export default function PolicyDashboard({ onBack }) {
  const { items, error, refresh } = usePolicyCatalog()
  const [busy, setBusy] = useState(null)
  const [notice, setNotice] = useState('')
  const [failure, setFailure] = useState('')
  const rows = items ?? []
  async function run(key, path, options) {
    setBusy(key)
    setFailure('')
    setNotice('')
    try {
      const result = await request(catalogUrl + path, options)
      setNotice(result.productName + ' · ' + (isIndexing(result) ? 'Queued for indexing' : result.active ? 'Activated' : 'Deactivated'))
      return true
    } catch (err) {
      const messages = {
        400: 'Check the edition fields and file.',
        409: key === 'upload' ? 'This PDF or edition already exists.' : 'Edition state changed. Check the refreshed list.',
        413: 'PDF exceeds the upload limit.',
        422: 'Use an unlocked PDF with selectable text within the page and text limits.',
      }
      setFailure(messages[err.status] || err.message)
      return false
    } finally {
      setBusy(null)
      refresh()
    }
  }
  return (
    <section className="catalog">
      <div className="review-title">
        <h1>Policy library</h1>
        <button className="btn-ghost" disabled={!!busy} onClick={onBack}><ArrowLeft size={16} /> Workspace</button>
      </div>
      <p>Activate an indexed edition to make it available for new claims.</p>
      {notice && <p role="status">{notice}</p>}
      {failure && <p role="alert">{failure}</p>}
      <div className="catalog-grid">
        <ImportForm insurers={[...new Set(rows.map(row => row.insurerName))].sort()} busy={busy} run={run} />
        <section className="panel editions">
          <header><h2>Policy editions</h2><button className="btn-ghost" onClick={refresh}><RefreshCw size={15} /> Refresh</button></header>
          {error && <p role="alert">Refresh failed. {error}</p>}
          {!items && !error && <p role="status">Loading…</p>}
          {items && <p>{rows.filter(row => row.active).length} active · {rows.filter(isIndexing).length} in progress · {rows.length} total</p>}
          {items && !rows.length && <p>Import a PDF to add your first edition.</p>}
          {rows.map(item => <Edition key={item.id} item={item} run={run} busy={busy} />)}
        </section>
      </div>
    </section>
  )
}
