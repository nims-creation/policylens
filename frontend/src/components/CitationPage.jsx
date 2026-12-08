import { useState } from 'react'
import { request } from '../api.js'

export default function CitationPage({ source }) {
  const [text, setText] = useState(null)
  const [visible, setVisible] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  async function toggle() {
    if (busy) return
    if (text !== null) {
      setVisible(!visible)
      return
    }
    setBusy(true)
    setError('')
    try {
      const page = await request(`/api/policy-versions/${source.policyVersionId}/pages/${source.pageNumber}`)
      if (page.policyVersionId !== source.policyVersionId || page.pageNumber !== source.pageNumber ||
          page.versionReference !== source.versionReference) {
        throw new Error('The returned page does not match this citation.')
      }
      setText(page.text?.trim() || 'No extractable text on this page.')
      setVisible(true)
    } catch (failure) {
      setError(failure.message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <div>
      <button type="button" disabled={busy} aria-expanded={visible} onClick={toggle}>
        {busy ? 'Loading page…' : visible ? 'Hide full page' : 'View full page'}
      </button>
      {error && <p role="alert">{error}</p>}
      {visible && <p style={{ whiteSpace: 'pre-wrap' }}>{text}</p>}
    </div>
  )
}
