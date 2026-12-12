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
    if (!/\.(pdf|jpe?g|png)$/i.test(file.name) || !file.size || file.size > 10 * 1024 * 1024) {
      setError('Choose a non-empty PDF, JPG or PNG up to 10 MB.')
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
      <label>Claim PDF or photo (10 MB, up to 16 MP)
        <input type="file" accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png" disabled={busy}
          onChange={event => {
            setFile(event.target.files[0] || null)
            setError('')
            setNotice('')
          }} />
      </label>
      <button disabled={!file || busy}>{busy ? 'Uploading…' : 'Upload PDF or photo'}</button>
      {error && <p role="alert">{error}</p>}
      {notice && <p role="status">{notice}</p>}
    </form>
  )
}
