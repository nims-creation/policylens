import { createPortal } from 'react-dom'
import { useEffect, useState } from 'react'
import { postJson, request } from '../api.js'

const SUGGESTIONS = [
  'What conditions apply to home health care?',
  'What conditions apply to room rent limits?',
  'What is the patient’s exact daily room-rent limit?',
]

function PageModal({ citation, onClose }) {
  const [text, setText] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    let cancelled = false
    request(`/api/policy-versions/${citation.policyVersionId}/pages/${citation.pageNumber}`)
      .then((page) => { if (!cancelled) setText(page.text?.trim() || 'No extractable text on this page.') })
      .catch((err) => { if (!cancelled) setError(err.message) })
    return () => { cancelled = true }
  }, [citation.policyVersionId, citation.pageNumber])

  return createPortal(
    <div className="overlay" onClick={onClose}>
      <div className="modal" onClick={(e) => e.stopPropagation()} role="dialog" aria-label="Policy page">
        <div className="modal-head">
          <h3 style={{ fontSize: 15 }}>
            Policy page {citation.pageNumber}
            <span className="mono faint" style={{ marginLeft: 10, fontSize: 12 }}>{citation.versionReference}</span>
          </h3>
          <button className="icon-btn" onClick={onClose} aria-label="Close">✕</button>
        </div>
        <div className="modal-body">
          {error && <p className="alert alert-error">{error}</p>}
          {!error && text === null && <div className="skeleton block" />}
          {!error && text !== null && text}
        </div>
      </div>
    </div>, document.body
  )
}

export default function PolicyAssistant({ claimReference, onAnswer }) {
  const [question, setQuestion] = useState('')
  const [result, setResult] = useState(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [page, setPage] = useState(null)

  async function ask(q) {
    const value = (q ?? question).trim()
    if (!value || busy) return
    setQuestion(value)
    setBusy(true); setError(''); setResult(null)
    try {
      const response = await postJson(`/api/claims/${encodeURIComponent(claimReference)}/review/policy-answer`, { question: value })
      setResult(response)
      onAnswer?.({ question: value, ...response })
    } catch (failure) {
      const messages = {
        429: 'Policy requests are rate limited. Wait before trying again or check your provider quota.',
        502: 'The policy service could not verify an answer. Try again later or check the original policy.',
        503: 'The policy service is temporarily unavailable. Try again later.',
        504: 'The policy request timed out. Your question is saved in this form. Try again later.',
      }
      setError(messages[failure.status] ?? failure.message)
    } finally {
      setBusy(false)
    }
  }

  const insufficient = result?.status === 'INSUFFICIENT_EVIDENCE'

  return (
    <section className="panel" aria-label="Policy assistant">
      <div className="panel-head">
        <h2><span className="section-icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round"><path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"/></svg></span>Policy assistant</h2>
        <span className="hint">Answers are grounded in the policy wording with page citations</span>
      </div>

      <form onSubmit={(e) => { e.preventDefault(); ask() }}>
        <div className="assistant-q">
          <label className="field" style={{ flex: 1 }}>Question about this policy
            <textarea value={question} disabled={busy} required rows={2}
              placeholder="What conditions apply to home health care?"
              onChange={(e) => { setQuestion(e.target.value); setResult(null); setError('') }} />
          </label>
        </div>
        <div className="suggestions">
          {SUGGESTIONS.map((s) => (
            <button type="button" key={s} className="suggestion" disabled={busy} onClick={() => ask(s)}>{s}</button>
          ))}
        </div>
        <div style={{ marginTop: 14 }}>
          <button className="btn btn-primary" disabled={busy || !question.trim()}>
            {busy && <span className="spin" />}{busy ? 'Searching policy…' : 'Ask policy'}
          </button>
        </div>
      </form>

      {error && <p className="alert alert-error" style={{ marginTop: 16 }} role="alert">{error}</p>}

      {result && (
        <div className={`answer-card ${insufficient ? 'insufficient' : 'answered'}`} aria-live="polite">
          <h3 style={{ fontSize: 15, marginBottom: 10 }}>{insufficient ? 'Insufficient evidence' : 'Policy answer'}</h3>
          <p className="answer-text">{result.answer}</p>
          {result.citations?.length > 0 && (
            <div className="citations">
              {result.citations.map((citation, index) => (
                <div className="citation" key={`${citation.pageNumber}-${citation.chunkNumber}-${index}`}>
                  <div className="citation-head">
                    <span className="page">Page {citation.pageNumber}</span>
                    <span>chunk {citation.chunkNumber}</span>
                    {citation.heading && <span>· {citation.heading}</span>}
                    <button className="btn btn-ghost btn-sm" style={{ marginLeft: 'auto' }} onClick={() => setPage(citation)}>View full page</button>
                  </div>
                  <p className="citation-text">{citation.text}</p>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {page && <PageModal citation={page} onClose={() => setPage(null)} />}
    </section>
  )
}