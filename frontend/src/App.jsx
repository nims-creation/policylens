import '@fontsource-variable/dm-sans/index.css'
import { ArrowRight, ArrowLeft, Search, Plus } from 'lucide-react'
import { GlassFolder, ReviewSteps, WorkspaceHeader } from './components/WorkspaceHeader.jsx'
import { useState } from 'react'
import EvaluationDashboard from './evaluation/EvaluationDashboard.jsx'
import PolicyDashboard from './components/PolicyDashboard.jsx'
import PolicyPicker from './components/PolicyPicker.jsx'
import ClaimDocuments from './components/ClaimDocuments.jsx'
import PolicyAssistant from './components/PolicyAssistant.jsx'
import ReviewDecision from './components/ReviewDecision.jsx'
import ReviewHistory from './components/ReviewHistory.jsx'
import ReviewReport from './components/ReviewReport.jsx'
import { request, postJson } from './api.js'

import AuthGate from './components/AuthGate.jsx'

export default function App() {
  if (import.meta.env.VITE_PUBLIC_DEMO === 'true') return <Workspace />
  return <AuthGate>{staff => <Workspace staff={staff} />}</AuthGate>
}

function Workspace({ staff }) {
  const publicDemo = import.meta.env.VITE_PUBLIC_DEMO === 'true'
  const [reports, setReports] = useState([])
  const [mode, setMode] = useState('open')
  const [reference, setReference] = useState('')
  const [claim, setClaim] = useState(null)
  const [history, setHistory] = useState([])
  const [documents, setDocuments] = useState(null)
  const [lastAnswer, setLastAnswer] = useState(null)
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
    const policyId = new FormData(event.currentTarget).get('policyVersionId')
    if (mode === 'create' && !policyId) return
    const value = reference.trim()
    if (loading || (!publicDemo && mode === 'open' && !value)) return

    setLoading(true)
    setClaim(null)
    setHistory([])
    setDocuments(null)
    setLastAnswer(null)
    setError('')
    setHistoryError('')

    try {
      const result = publicDemo
        ? await postJson('/api/demo/claim', {})
        : mode === 'create'
          ? await postJson('/api/claims', { policyVersionId: Number(policyId) })
          : await request(`/api/claims/${encodeURIComponent(value)}`)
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

  if (!publicDemo && mode === 'evaluations') return (
    <main>
      <WorkspaceHeader publicDemo={false} />
      <EvaluationDashboard reports={reports} setReports={setReports} onBack={() => setMode('open')} />
    </main>
  )

  if (staff?.role === 'ADMIN' && mode === 'policies') return (
    <main>
      <WorkspaceHeader publicDemo={false} />
      <PolicyDashboard onBack={() => setMode('create')} />
    </main>
  )

  const reviewed = claim?.reviewStatus === 'REVIEWED'

  return (
    <main className={claim ? 'reviewing' : 'landing'}>
      <WorkspaceHeader publicDemo={publicDemo} />
      {claim ? (
        <div className="review-title">
          <h1>Claim review</h1>
          <button className="btn-ghost" disabled={loading} onClick={() => { setClaim(null); setError('') }}>
            <ArrowLeft size={16} /> Workspace
          </button>
        </div>
      ) : (
        <>
          <section className="panel intake" aria-label="Claim intake">
            <GlassFolder />
            <div className="intake-content">
                <p className="eyebrow">{publicDemo ? 'Synthetic hospital claim' : 'Hospital insurance'}</p>
                <h1>Claim workspace</h1>
                {publicDemo ? (
                  <form onSubmit={openClaim}>
                    <p>Investigate a ₹3,600 discrepancy across two sample documents and check the Optima Secure policy.</p>
                    <button disabled={loading}>{loading ? 'Opening…' : 'Open demo claim'} <ArrowRight size={18} /></button>
                  </form>
                ) : (
                  <>
                    <div className="switcher">
                      <button type="button" disabled={loading} aria-pressed={mode === 'open'} onClick={() => setMode('open')}><Search size={16} /> Open claim</button>
                      <button type="button" disabled={loading} aria-pressed={mode === 'create'} onClick={() => setMode('create')}><Plus size={17} /> New claim</button>
                    </div>
                    <form onSubmit={openClaim}>
                      {mode === 'open' ? (
                        <label>Claim reference
                          <input value={reference} onChange={e => setReference(e.target.value)} placeholder="Enter claim reference (CL-…)" disabled={loading} required />
                        </label>
                      ) : (
                        <PolicyPicker disabled={loading} />
                      )}
                      {mode === 'open' && (
                        <button type="submit" disabled={loading}>
                          {loading ? 'Loading…' : 'Find claim'} <ArrowRight size={17} />
                        </button>
                      )}
                    </form>
                    <button className="btn-ghost manage-link" disabled={loading} onClick={() => setMode('evaluations')}>Evaluations <ArrowRight size={16} /></button>
                    {staff?.role === 'ADMIN' && <button className="btn-ghost manage-link" disabled={loading} onClick={() => { setError(''); setMode('policies') }}>Manage policies <ArrowRight size={16} /></button>}
                  </>
                )}
            </div>
          </section>
        {error && <p role="alert">{error}</p>}
        <ReviewSteps />
        </>
      )}

      {claim && error && <p role="alert" style={{ marginTop: '1rem' }}>{error}</p>}

      {claim && (
        <>
          <section className="panel summary" aria-label="Claim details">
            <dl>
              <div><dt>Claim reference</dt><dd className="mono">{claim.claimReference}</dd></div>
              <div><dt>Policy version ID</dt><dd>{claim.policyVersionId}</dd></div>
            </dl>
            <span className={`pill ${reviewed ? 'status-reviewed' : 'status-open'}`}>
              <span className="dot" />{claim.reviewStatus?.replaceAll('_', ' ')}
            </span>
          </section>

          <div className="workspace">
            <div className="col">
              <ClaimDocuments onDocuments={setDocuments} key={claim.claimReference} claimReference={claim.claimReference} />
              <PolicyAssistant key={claim.claimReference} claimReference={claim.claimReference} onAnswer={setLastAnswer} />
            </div>
            <div className="col">
              <ReviewDecision key={claim.claimReference} claim={claim} busy={loading} setBusy={setLoading} onRefresh={refreshReview} />
              {historyError && <p role="alert">{historyError}</p>}
              <ReviewHistory history={history} />
            </div>
            <div className="full">
              <ReviewReport documents={documents} claim={claim} history={history} lastAnswer={lastAnswer} />
            </div>
          </div>
        </>
      )}
    </main>
  )
}
