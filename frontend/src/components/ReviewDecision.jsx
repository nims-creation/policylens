import { useContext } from 'react'
import { StaffContext } from '../staff.js'
import { useState } from 'react'
import { postJson } from '../api.js'
import { useToast } from './Toast.jsx'

const OPTIONS = [
  { value: 'REQUEST_DOCUMENTS', label: 'Request documents', desc: 'Ask the claimant for missing bills, forms or records before deciding.', cls: 'request' },
  { value: 'APPROVE', label: 'Approve claim', desc: 'Record a final approval with the policy evidence supporting it.', cls: 'approve' },
  { value: 'REJECT', label: 'Reject claim', desc: 'Record a final rejection with the exact clause and reason.', cls: 'reject' },
]

export default function ReviewDecision({ claim, busy, setBusy, onRefresh }) {
  const staff = useContext(StaffContext)
  const toast = useToast()
  const [decision, setDecision] = useState('')
  const [reviewer, setReviewer] = useState(staff?.username || '')
  const [reason, setReason] = useState('')
  const [error, setError] = useState('')

  async function submit(event) {
    event.preventDefault()
    if (busy || !decision || !reviewer.trim() || !reason.trim()) return
    setBusy(true); setError('')
    const route = decision === 'REQUEST_DOCUMENTS' ? 'request-documents' : 'final-decision'
    const body = { reviewerId: reviewer.trim(), reason: reason.trim() }
    if (route === 'final-decision') body.decision = decision
    try {
      await postJson(`/api/claims/${encodeURIComponent(claim.claimReference)}/review/${route}`, body)
      toast('Review action recorded', 'success')
      setReason(''); setDecision('')
      await onRefresh()
    } catch (failure) {
      setError(failure.message)
    } finally {
      setBusy(false)
    }
  }

  if (claim.reviewStatus === 'REVIEWED') {
    return (
      <section className="panel">
        <div className="panel-head"><h2>Reviewer decision</h2><span className="pill status-reviewed"><span className="dot" />Final decision recorded</span></div>
        <p className="muted">This claim is reviewed. See the decision timeline below for the full audit trail.</p>
      </section>
    )
  }

  return (
    <section className="panel" aria-label="Reviewer decision">
      <div className="panel-head">
        <h2><span className="section-icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round"><path d="M9 11l3 3L22 4"/><path d="M21 12v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h11"/></svg></span>Reviewer decision</h2>
        <span className="hint">Recorded against the claim audit trail</span>
      </div>

      <form onSubmit={submit}>
        <fieldset disabled={busy} style={{ border: 0, padding: 0, margin: 0 }}>
          <div className="decision-grid" role="radiogroup" aria-label="Decision">
            {OPTIONS.map((option) => (
              <button type="button" key={option.value}
                className={`decision-option ${decision === option.value ? `selected ${option.cls}` : ''}`}
                aria-pressed={decision === option.value}
                onClick={() => setDecision(option.value)}>
                <strong>{option.label}</strong>
                <span>{option.desc}</span>
              </button>
            ))}
          </div>

          <div className="row">
            <label className="field">Reviewer ID
              <input readOnly={!!staff} value={reviewer} maxLength={128} onChange={(e) => setReviewer(e.target.value)} required placeholder="your.id@company" />
            </label>
            <label className="field" style={{ flex: 2 }}>Reason
              <textarea value={reason} onChange={(e) => setReason(e.target.value)} required rows={2}
                placeholder="Cite the policy clause or missing document…" />
            </label>
          </div>

          <div style={{ marginTop: 16 }}>
            <button className="btn btn-primary" disabled={!decision || !reviewer.trim() || !reason.trim()}>
              {busy && <span className="spin" />}Record decision
            </button>
          </div>
        </fieldset>
      </form>

      {error && <p className="alert alert-error" style={{ marginTop: 16 }} role="alert">{error}</p>}
    </section>
  )
}