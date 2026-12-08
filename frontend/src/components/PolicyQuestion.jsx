import { useState } from 'react'
import { postJson } from '../api.js'
import CitationPage from './CitationPage.jsx'

export default function PolicyQuestion({ claimReference }) {
  const [question, setQuestion] = useState('')
  const [result, setResult] = useState(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  async function ask(event) {
    event.preventDefault()
    if (!question.trim() || busy) return
    setBusy(true)
    setError('')
    setResult(null)
    try {
      const response = await postJson(
        `/api/claims/${encodeURIComponent(claimReference)}/review/policy-answer`,
        { question: question.trim() },
      )
      setResult(response)
    } catch (failure) {
      setError(failure.message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <section className="panel" aria-label="Policy evidence">
      <h2>Policy evidence</h2>
      <form onSubmit={ask}>
        <label>Question about this policy
          <textarea value={question} disabled={busy} required rows={2}
            placeholder="What conditions apply to home health care?"
            onChange={event => {
              setQuestion(event.target.value)
              setResult(null)
              setError('')
            }} />
        </label>
        <button disabled={busy || !question.trim()}>{busy ? 'Searching policy…' : 'Ask policy'}</button>
      </form>
      {error && <p role="alert">{error}</p>}
      {result && (
        <div aria-live="polite">
          <h3>{result.status === 'INSUFFICIENT_EVIDENCE' ? 'Insufficient evidence' : 'Policy answer'}</h3>
          <p>{result.answer}</p>
          {result.citations.map(source => (
            <details key={`${source.policyVersionId}-${source.pageNumber}-${source.chunkNumber}`}>
              <summary>Page {source.pageNumber} · {source.heading || `Passage ${source.chunkNumber}`}</summary>
              <small>{source.versionReference} · Passage {source.chunkNumber}</small>
              <blockquote>{source.text}</blockquote>
              <CitationPage source={source} />
            </details>
          ))}
        </div>
      )}
    </section>
  )
}
