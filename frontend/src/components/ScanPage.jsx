import { useState } from 'react'
import { request } from '../api.js'

export default function ScanPage({ url }) {
  const [page, setPage] = useState('1')
  const [busy, setBusy] = useState(false)
  const [result, setResult] = useState(null)
  const [error, setError] = useState('')
  async function scan(event) {
    event.preventDefault()
    setBusy(true)
    setResult(null)
    setError('')
    try {
      setResult(await request(`${url}?page=${encodeURIComponent(page)}`, { method: 'POST' }))
    } catch (err) {
      setError(err.message)
    } finally {
      setBusy(false)
    }
  }
  return <details><summary>Read scanned page with Gemini</summary>
    <form onSubmit={scan}><label>PDF page <input type="number" min="1" required value={page}
      disabled={busy} onChange={event => setPage(event.target.value)} /></label>
      <button disabled={busy}>{busy ? 'Reading…' : 'Extract fields'}</button></form>
    {result && <p>Page {result.pageNumber} · Bill number {result.fields.billNumber ?? 'unreadable'} ·
      Amount {result.fields.amountInr == null ? 'unreadable' : `₹${result.fields.amountInr}`}</p>}
    {error && <p role="alert">{error}</p>}
  </details>
}
