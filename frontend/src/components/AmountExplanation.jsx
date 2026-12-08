import { useState } from 'react'

export default function AmountExplanation({ claimReference, billId, formId }) {
  const [text, setText] = useState('')
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  async function explain() {
    if (loading || text) return
    setLoading(true)
    setError('')
    try {
      const params = new URLSearchParams({ billDocumentId: billId, formDocumentId: formId })
      const path = `/api/claims/${encodeURIComponent(claimReference)}/review/amount-explanation`
      const response = await fetch(`${path}?${params}`, {
        method: 'POST',
        headers: { Accept: 'text/plain' },
      })
      if (!response.ok) throw new Error(`Explanation unavailable (HTTP ${response.status}).`)
      const answer = (await response.text()).trim()
      if (!answer) throw new Error('The explanation was empty.')
      setText(answer)
    } catch (failure) {
      setError(failure.message)
    } finally {
      setLoading(false)
    }
  }

  return (
    <div>
      {!text && (
        <button type="button" onClick={explain} disabled={loading}>
          {loading ? 'Generating explanation…' : 'Explain comparison'}
        </button>
      )}
      {error && <p role="alert">{error}</p>}
      {text && <p role="status">{text}</p>}
    </div>
  )
}
