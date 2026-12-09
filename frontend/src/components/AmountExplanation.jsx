import { useEffect, useRef, useState } from 'react'

export default function AmountExplanation({ claimReference, billId, formId }) {
  const active = useRef(null)
  const [text, setText] = useState('')
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  useEffect(() => () => active.current?.close(), [])

  function explain() {
    if (active.current) return
    setLoading(true)
    setText('')
    setError('')
    const params = new URLSearchParams({ billDocumentId: billId, formDocumentId: formId })
    const path = `/api/claims/${encodeURIComponent(claimReference)}/review/amount-explanation/stream`
    const stream = new EventSource(`${path}?${params}`)
    active.current = stream

    function finish(message = '') {
      stream.close()
      active.current = null
      setLoading(false)
      setError(message)
    }

    stream.addEventListener('token', event => {
      const { text: token } = JSON.parse(event.data)
      setText(current => current + token)
    })
    stream.addEventListener('done', () => finish())
    stream.addEventListener('failed', event => finish(JSON.parse(event.data).text))
    stream.onerror = () => finish('Explanation interrupted. Retry to start again.')
  }

  return (
    <div>
      {(!text || error) && (
        <button type="button" disabled={loading} onClick={explain}>
          {loading ? 'Generating explanation…' : 'Explain comparison'}
        </button>
      )}
      {text && <p aria-busy={loading}>{text}</p>}
      {error && <p role="alert">{error}</p>}
    </div>
  )
}
