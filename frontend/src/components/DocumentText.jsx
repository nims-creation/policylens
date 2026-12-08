import { useState } from 'react'

export default function DocumentText({ textUrl }) {
  const [pages, setPages] = useState(null)
  const [expanded, setExpanded] = useState(false)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')

  async function toggleText() {
    if (expanded) {
      setExpanded(false)
      return
    }

    setExpanded(true)

    if (pages !== null) return

    setLoading(true)
    setError('')

    try {
      const response = await fetch(textUrl, {
        headers: { Accept: 'application/json' },
      })

      if (!response.ok) {
        throw new Error(`Could not load document text (HTTP ${response.status}).`)
      }

      const result = await response.json()
      if (!Array.isArray(result)) {
        throw new Error('Expected a list of document pages.')
      }

      setPages(result)
    } catch (err) {
      setError(err.message)
      setExpanded(false)
    } finally {
      setLoading(false)
    }
  }

  let buttonLabel = 'Show extracted text'
  if (loading) buttonLabel = 'Loading text…'
  else if (expanded) buttonLabel = 'Hide text'
  else if (error) buttonLabel = 'Retry loading text'

  return (
    <div>
      <button
        type="button"
        onClick={toggleText}
        disabled={loading}
        aria-expanded={expanded}
      >
        {buttonLabel}
      </button>

      {error && <p role="alert">{error}</p>}

      {expanded && pages?.length === 0 && <p>No pages returned.</p>}

      {expanded && pages?.map((page) => (
        <section key={page.pageNumber} aria-label={`Page ${page.pageNumber}`}>
          <h3>Page {page.pageNumber}</h3>
          <p style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>
            {page.text?.trim() || 'No extractable text on this page.'}
          </p>
        </section>
      ))}
    </div>
  )
}