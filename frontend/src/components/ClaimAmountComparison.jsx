import { useState } from 'react'
import AmountExplanation from './AmountExplanation.jsx'

const currency = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  minimumFractionDigits: 0,
  maximumFractionDigits: 2,
})

function formatEvidence(evidence) {
  if (evidence?.value == null) return 'Unavailable'

  const amount = currency.format(evidence.value) + (evidence.source === 'REVIEWER' ? ' · Reviewer verified' : '')
  return evidence.pageNumber == null
    ? amount
    : `${amount} (page ${evidence.pageNumber})`
}

export default function ClaimAmountComparison({ claimReference, documents }) {
  const [billId, setBillId] = useState('')
  const [formId, setFormId] = useState('')
  const [result, setResult] = useState(null)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  async function compare(event) {
    event.preventDefault()
    if (!billId || !formId || billId === formId || loading) return

    setLoading(true)
    setError('')
    setResult(null)

    try {
      const params = new URLSearchParams({
        billDocumentId: billId,
        formDocumentId: formId,
      })
      const path = `/api/claims/${encodeURIComponent(claimReference)}/review/amount-comparison`
      const response = await fetch(`${path}?${params}`, {
        headers: { Accept: 'application/json' },
      })

      if (!response.ok) {
        throw new Error(`Could not compare amounts (HTTP ${response.status}).`)
      }

      setResult(await response.json())
    } catch (err) {
      setError(err.message)
    } finally {
      setLoading(false)
    }
  }

  function changeSelection(setId, value) {
    setId(value)
    setResult(null)
    setError('')
  }

  return (
    <section aria-label="Amount comparison">
      <h3>Compare amounts</h3>
      <form onSubmit={compare}>
        <fieldset disabled={loading}>
          <legend>Select the two documents</legend>

          <label>
            Hospital bill{' '}
            <select
              value={billId}
              onChange={(event) => changeSelection(setBillId, event.target.value)}
              required
            >
              <option value="">Select bill</option>
              {documents.map((doc) => (
                <option
                  key={doc.documentId}
                  value={doc.documentId}
                  disabled={String(doc.documentId) === formId}
                >
                  {doc.originalFilename} (ID {doc.documentId})
                </option>
              ))}
            </select>
          </label>

          <label>
            Claim form{' '}
            <select
              value={formId}
              onChange={(event) => changeSelection(setFormId, event.target.value)}
              required
            >
              <option value="">Select form</option>
              {documents.map((doc) => (
                <option
                  key={doc.documentId}
                  value={doc.documentId}
                  disabled={String(doc.documentId) === billId}
                >
                  {doc.originalFilename} (ID {doc.documentId})
                </option>
              ))}
            </select>
          </label>

          <button type="submit" disabled={!billId || !formId}>
            {loading ? 'Comparing…' : 'Compare amounts'}
          </button>
        </fieldset>
      </form>

      {error && <p role="alert">{error}</p>}

      {result && (
        <dl aria-live="polite">
          <dt>Comparison status</dt>
          <dd><span className={`pill ${result.status === 'MATCH' ? 'status-approve' : 'status-request'}`}>{result.status}</span></dd>
          <dt>Hospital bill total</dt>
          <dd>{formatEvidence(result.billTotal)}</dd>
          <dt>Claimed amount</dt>
          <dd>{formatEvidence(result.claimedAmount)}</dd>
          <dt>Difference (claimed minus billed)</dt>
          <dd>
            {result.difference == null
              ? 'Unavailable'
              : currency.format(result.difference)}
          </dd>
        </dl>
      )}
      {result && (
        <AmountExplanation claimReference={claimReference} billId={billId} formId={formId} />
      )}
    </section>
  )
}
