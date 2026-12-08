import { useState } from 'react'
import ClaimDocuments from './components/ClaimDocuments.jsx'

async function getJson(path) {
  const response = await fetch(path, {
    headers: { Accept: 'application/json' },
  })

  if (!response.ok) {
    throw new Error(`Request failed (HTTP ${response.status}).`)
  }

  return response.json()
}

export default function App() {
  const [reference, setReference] = useState('')
  const [claim, setClaim] = useState(null)
  const [history, setHistory] = useState([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [historyError, setHistoryError] = useState('')

  async function openClaim(event) {
    event.preventDefault()
    const value = reference.trim()
    if (!value || loading) return

    setLoading(true)
    setClaim(null)
    setHistory([])
    setError('')
    setHistoryError('')

    const path = `/api/claims/${encodeURIComponent(value)}`

    try {
      const result = await getJson(path)
      setClaim(result)

      try {
        const entries = await getJson(`${path}/review/history`)
        if (!Array.isArray(entries)) {
          throw new Error('Expected a list of review entries.')
        }
        setHistory(entries)
      } catch (err) {
        setHistoryError(`Review history could not be loaded. ${err.message}`)
      }
    } catch (err) {
      setError(`Claim could not be loaded. ${err.message}`)
    } finally {
      setLoading(false)
    }
  }

  return (
    <main>
      <h1>PolicyLens</h1>
      <form onSubmit={openClaim}>
        <label htmlFor="claim-reference">Claim reference </label>
        <input
          id="claim-reference"
          value={reference}
          onChange={(event) => setReference(event.target.value)}
          placeholder="CL-..."
          disabled={loading}
          required
        />
        <button type="submit" disabled={loading || !reference.trim()}>
          {loading ? 'Loading…' : 'Open claim'}
        </button>
      </form>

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