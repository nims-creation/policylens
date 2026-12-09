import { useState } from 'react'
import ClaimDocuments from './components/ClaimDocuments.jsx'
import ReviewDecision from './components/ReviewDecision.jsx'
import PolicyQuestion from './components/PolicyQuestion.jsx'

import { request, postJson } from './api.js'

export default function App() {
  const publicDemo = import.meta.env.VITE_PUBLIC_DEMO === 'true'
  const [mode, setMode] = useState('open')
  const [policyId, setPolicyId] = useState('')
  const [reference, setReference] = useState('')
  const [claim, setClaim] = useState(null)
  const [history, setHistory] = useState([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [historyError, setHistoryError] = useState('')

  async function loadHistory(claimReference) {
    try {
      const entries = await request(`/api/claims/${encodeURIComponent(claimReference)}/review/history`)
      if (!Array.isArray(entries)) throw new Error('Expected a list of review entries.')
      setHistory(entries)
      setHistoryError('')
    } catch (err) {
      setHistory([])
      setHistoryError(`Review history could not be loaded. ${err.message}`)
    }
  }

  async function refreshReview() {
    try {
      setClaim(await request(`/api/claims/${encodeURIComponent(claim.claimReference)}`))
    } catch (err) {
      setError(`Decision saved. Reopen this claim to refresh its status. ${err.message}`)
      setClaim(null)
      return
    }
    await loadHistory(claim.claimReference)
  }

  async function openClaim(event) {
    event.preventDefault()
    const value = reference.trim()
    if (loading || (!publicDemo && mode === 'open' && !value)) return

    setLoading(true)
    setClaim(null)
    setHistory([])
    setError('')
    setHistoryError('')

    const path = `/api/claims/${encodeURIComponent(value)}`

    try {
      const result = publicDemo ? await postJson('/api/demo/claim', {}) : mode === 'create'
        ? await postJson('/api/claims', { policyVersionId: Number(policyId) })
        : await request(path)
      setReference(result.claimReference)
      setMode('open')
      setClaim(result)

      await loadHistory(result.claimReference)
    } catch (err) {
      setError(`Claim request failed. ${err.message}`)
    } finally {
      setLoading(false)
    }
  }

  return (
    <main>
      <header className="masthead"><span className="brand">PolicyLens</span></header>
      <h1>Claim workspace</h1>
      <section className="panel intake" aria-label="Claim intake">
        {publicDemo ? <form onSubmit={openClaim}><p>Review a synthetic hospital bill and claim form using the Optima Secure wording.</p>
          <button disabled={loading}>{loading ? 'Opening…' : 'Open demo claim'}</button></form> : <>
        <div className="switcher">
          <button disabled={loading} aria-pressed={mode === 'open'} onClick={() => setMode('open')}>Open claim</button>
          <button disabled={loading} aria-pressed={mode === 'create'} onClick={() => setMode('create')}>New claim</button>
        </div>
        <form onSubmit={openClaim}>
          {mode === 'open' ? (
            <label>Claim reference
              <input value={reference} onChange={event => setReference(event.target.value)}
                placeholder="CL-…" disabled={loading} required />
            </label>
          ) : (
            <label>Policy version ID
              <input type="number" min="1" max={Number.MAX_SAFE_INTEGER} step="1" value={policyId}
                onChange={event => setPolicyId(event.target.value)} disabled={loading} required />
            </label>
          )}
          <button disabled={loading} type="submit">
            {loading ? 'Loading…' : mode === 'create' ? 'Create claim' : 'Find claim'}
          </button>
        </form></>}
      </section>

      {error && <p role="alert">{error}</p>}

      {claim && (
        <div className="workspace">
          <section className="panel overview">
          <h2>Claim details</h2>
          <dl className="metadata">
            <div><dt>Claim reference</dt><dd>{claim.claimReference}</dd></div>
            <div><dt>Review status</dt><dd>{claim.reviewStatus}</dd></div>
            <div><dt>Policy version ID</dt><dd>{claim.policyVersionId}</dd></div>
          </dl>
          </section>

          <ClaimDocuments key={claim.claimReference} claimReference={claim.claimReference} />
          <PolicyQuestion key={claim.claimReference} claimReference={claim.claimReference} />
          <ReviewDecision key={claim.claimReference} claim={claim} busy={loading}
            setBusy={setLoading} onRefresh={refreshReview} />
          <section className="panel">
          <h2>Review history</h2>
          {loading && <p role="status">Loading review history…</p>}
          {historyError && <p role="alert">{historyError}</p>}
          {!loading && !historyError && history.length === 0 && (
            <p>No review decisions recorded yet.</p>
          )}
          <ul>
            {history.map((entry) => (
              <li key={entry.id}>
                <strong>{entry.decision}</strong> — {entry.reviewerId}
                {entry.decidedAt && <time dateTime={entry.decidedAt}>{new Date(entry.decidedAt).toLocaleString()}</time>}
                <p>{entry.reason}</p>
              </li>
            ))}
          </ul>
          </section>
        </div>
      )}
    </main>
  )
}
