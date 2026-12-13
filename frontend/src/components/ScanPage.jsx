import { useContext } from 'react'
import { StaffContext } from '../staff.js'
import { useState } from 'react'
import { postJson, request } from '../api.js'

export default function ScanPage({ url, photo, onSaved }) {
  const staff = useContext(StaffContext)
  const demo = import.meta.env.VITE_PUBLIC_DEMO === 'true'
  const [page, setPage] = useState('1')
  const [role, setRole] = useState('BILL')
  const [busy, setBusy] = useState(false)
  const [result, setResult] = useState(null)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [amount, setAmount] = useState('')
  const [number, setNumber] = useState('')
  const [confirmed, setConfirmed] = useState(false)

  function reset() {
    setResult(null)
    setAmount('')
    setNumber('')
    setError('')
    setNotice('')
    setConfirmed(false)
  }

  async function scan() {
    if (!page || busy) return
    reset()
    setBusy(true)
    try {
      const params = new URLSearchParams({ page, role })
      const reading = await request(`${url}/scan?${params}`, { method: 'POST' })
      setResult(reading)
      setAmount(String(reading.fields.amountInr ?? ''))
      setNumber(reading.fields.billNumber ?? '')
    } catch (err) {
      setError(err.message)
    } finally {
      setBusy(false)
    }
  }

  async function save(event) {
    event.preventDefault()
    if (!confirmed || busy) return
    const reviewerId = new FormData(event.currentTarget).get('reviewer').trim()
    setBusy(true)
    setError('')
    setNotice('')
    try {
      await postJson(url + '/verified-amount', {
        role, pageNumber: Number(page), amountInr: Number(amount),
        billNumber: number.trim() || null, reviewerId,
      })
      setNotice('Verified amount saved. Compare amounts again to see the updated result.')
      setConfirmed(false)
      onSaved()
    } catch (err) {
      setError(err.message)
    } finally {
      setBusy(false)
    }
  }

  return <details className="scan-review">
    <summary>Read scanned page with Gemini</summary>
    <p>Extract fields checks PDF text first. If incomplete, it sends the selected page or photo to Gemini.
      Only use synthetic or authorized documents.</p>
    <fieldset disabled={busy}>
      <legend>Source</legend>
      {['BILL', 'FORM'].map(item => <label key={item}>
        <input type="radio" checked={role === item} onChange={() => { reset(); setRole(item) }} />
        {item === 'BILL' ? 'Hospital bill' : 'Claim form'}
      </label>)}
      {!photo && <label>PDF page <input type="number" min="1" value={page}
        onChange={event => { reset(); setPage(event.target.value) }} /></label>}
      <button type="button" disabled={!Number.isInteger(Number(page)) || Number(page) < 1}
        onClick={scan}>{busy ? 'Working…' : 'Extract fields'}</button>
    </fieldset>
    {result && <div role="status">
      <p>{result.source} · Page {result.pageNumber} · Bill number {result.fields.billNumber ?? 'unreadable'} ·
        Amount {result.fields.amountInr == null ? 'unreadable' : '₹' + result.fields.amountInr}</p>
      <p>Line item sum · {result.sumCheck.replaceAll('_', ' ')}</p>
      {result.sumCheck === 'MISMATCH' && <p role="alert">Charges disagree with the total. Check each line before saving.</p>}
    </div>}
    {!demo && <form onSubmit={save} onChange={event => {
      if (event.target.type !== 'checkbox') setConfirmed(false)
      setNotice('')
    }}>
      <fieldset disabled={busy}>
        <legend>Verify or enter manually</legend>
        <label>Bill number (optional)<input maxLength={128} value={number}
          onChange={event => setNumber(event.target.value)} /></label>
        <label>Verified total (₹)<input type="number" step="0.01" min="0.01" max="9999999999.99"
          required value={amount} onChange={event => setAmount(event.target.value)} /></label>
        <label>Reviewer ID<input name="reviewer" defaultValue={staff?.username} readOnly={!!staff} maxLength={128} required /></label>
        <label><input type="checkbox" checked={confirmed} required
          onChange={event => setConfirmed(event.target.checked)} /> I checked the original and verified this total.</label>
        <button disabled={!confirmed || !Number.isInteger(Number(page)) || Number(page) < 1}>Save verified amount</button>
      </fieldset>
    </form>}
    {notice && <p role="status">{notice}</p>}
    {error && <p role="alert">{error}</p>}
  </details>
}
