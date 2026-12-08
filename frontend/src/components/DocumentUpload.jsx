import { useState } from 'react'
import { request } from '../api.js'

export default function DocumentUpload({ documentsUrl, onUploaded }) {
  const [file, setFile] = useState(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  async function upload(event) {
    event.preventDefault()
    if (busy || !file) return
    const form = event.currentTarget
    setError('')
    setNotice('')
    if (!file.name.toLowerCase().endsWith('.pdf') || !file.size || file.size > 10 * 1024 * 1024) {
      setError('Choose a non-empty PDF up to 10 MB.')
      return
    }
    setBusy(true)
    try {
      const body = new FormData()
      body.append('file', file)
      const saved = await request(documentsUrl, { method: 'POST', body })
      onUploaded(saved)
      setNotice(`Uploaded ${saved.originalFilename}.`)
      setFile(null)
      form.reset()
    } catch (failure) {
      setError(failure.message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <form onSubmit={upload}>
      <label>Claim PDF
        <input type="file" accept=".pdf,application/pdf" disabled={busy}
          onChange={event => {
            setFile(event.target.files[0] || null)
            setError('')
            setNotice('')
          }} />
      </label>
      <button disabled={!file || busy}>{busy ? 'Uploading…' : 'Upload PDF'}</button>
      {error && <p role="alert">{error}</p>}
      {notice && <p role="status">{notice}</p>}
    </form>
  )
}
