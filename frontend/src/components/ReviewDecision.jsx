import { useState } from 'react'
import { postJson } from '../api.js'

export default function ReviewDecision({ claim, busy, setBusy, onRefresh }) {
  const [decision, setDecision] = useState('')
  const [reviewer, setReviewer] = useState('')
  const [reason, setReason] = useState('')
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  async function submit(event) {
    event.preventDefault()
    if (busy || !decision || !reviewer.trim() || !reason.trim()) return
    setBusy(true)
    setError('')
    setNotice('')
    const route = decision === 'REQUEST_DOCUMENTS' ? 'request-documents' : 'final-decision'
    const body = { reviewerId: reviewer.trim(), reason: reason.trim() }
    if (route === 'final-decision') body.decision = decision
    try {
      await postJson(`/api/claims/${encodeURIComponent(claim.claimReference)}/review/${route}`, body)
      setNotice('Review action recorded.')
      setReason('')
      setDecision('')
      await onRefresh()
    } catch (failure) {
      setError(failure.message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <section className="panel" aria-label="Reviewer decision">
      <h2>Reviewer decision</h2>
      {claim.reviewStatus === 'REVIEWED' ? <p>Final decision recorded. See review history below.</p> : (
        <form onSubmit={submit}>
          <fieldset disabled={busy}>
            <label>Action
              <select value={decision} onChange={e => setDecision(e.target.value)} required>
                <option value="">Select action</option>
                <option value="REQUEST_DOCUMENTS">Request documents</option>
                <option value="APPROVE">Approve claim</option>
                <option value="REJECT">Reject claim</option>
              </select>
            </label>
            <label>Reviewer ID
              <input value={reviewer} maxLength={128} onChange={e => setReviewer(e.target.value)} required />
            </label>
            <label>Reason
              <textarea value={reason} onChange={e => setReason(e.target.value)} required rows={2} />
            </label>
            <button disabled={!decision || !reviewer.trim() || !reason.trim()}>Record decision</button>
          </fieldset>
        </form>
      )}
      {notice && <p role="status">{notice}</p>}
      {error && <p role="alert">{error}</p>}
    </section>
  )
}
