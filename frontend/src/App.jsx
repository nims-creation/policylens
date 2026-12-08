import { useState } from 'react'
import ClaimDocuments from './components/ClaimDocuments.jsx'
import PolicyQuestion from './components/PolicyQuestion.jsx'

import { request, postJson } from './api.js'

export default function App() {
  const [mode, setMode] = useState('open')
  const [policyId, setPolicyId] = useState('')
  const [reference, setReference] = useState('')
  const [claim, setClaim] = useState(null)
  const [history, setHistory] = useState([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [historyError, setHistoryError] = useState('')

  async function openClaim(event) {
    event.preventDefault()
    const value = reference.trim()
    if (loading || (mode === 'open' && !value)) return

    setLoading(true)
    setClaim(null)
    setHistory([])
    setError('')
    setHistoryError('')

    const path = `/api/claims/${encodeURIComponent(value)}`

    try {
      const result = mode === 'create'
        ? await postJson('/api/claims', { policyVersionId: Number(policyId) })
        : await request(path)
      setReference(result.claimReference)
      setMode('open')
      setClaim(result)

      try {
        const entries = await request(`/api/claims/${encodeURIComponent(result.claimReference)}/review/history`)
        if (!Array.isArray(entries)) {
          throw new Error('Expected a list of review entries.')
        }
        setHistory(entries)
      } catch (err) {
        setHistoryError(`Review history could not be loaded. ${err.message}`)
      }
    } catch (err) {
      setError(`Claim request failed. ${err.message}`)
    } finally {
      setLoading(false)
    }
  }

  return (
    <main>
      <h1>PolicyLens</h1>
      <section aria-label="Claim intake">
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
        </form>
      </section>

      {error && <p role="alert">{error}</p>}

      {claim && (
        <section>
          <h2>Claim details</h2>
          <dl>
            <dt>Claim reference</dt>
            <dd>{claim.claimReference}</dd>
            <dt>Review status</dt>
            <dd>{claim.reviewStatus}</dd>
            <dt>Policy version ID</dt>
            <dd>{claim.policyVersionId}</dd>
          </dl>

          <ClaimDocuments key={claim.claimReference} claimReference={claim.claimReference} />
          <PolicyQuestion key={claim.claimReference} claimReference={claim.claimReference} />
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
                <p>{entry.reason}</p>
              </li>
            ))}
          </ul>
        </section>
      )}
    </main>
  )
}
