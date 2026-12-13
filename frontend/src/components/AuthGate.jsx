import { useEffect, useState } from 'react'
import { LogOut, ShieldCheck, UserPlus } from 'lucide-react'
import { getJson, postJson } from '../api.js'
import { StaffContext } from '../staff.js'
import './staff.css'

function Credentials({ register = false, onSuccess }) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  async function submit(event) {
    event.preventDefault()
    const data = Object.fromEntries(new FormData(event.currentTarget))
    if (busy) return
    setBusy(true)
    setError('')
    try {
      onSuccess(await postJson(register ? '/api/auth/register' : '/api/auth/login', data))
    } catch (err) {
      setError(err.status === 409 ? 'That username is taken.' :
        err.status === 401 ? 'Check your username and password.' :
        err.status === 400 ? 'Check the username and password requirements.' :
        'Unable to connect. Check the server and try again.')
    } finally {
      setBusy(false)
    }
  }
  return (
    <form className="staff-card" onSubmit={submit}>
      <span className="eyebrow"><ShieldCheck size={18} /> PolicyLens</span>
      <h1>{register ? 'Add reviewer' : 'Staff sign in'}</h1>
      <p>{register ? 'Use 3–64 characters for the username. Start with a letter or digit. Passwords need at least 12 characters and at most 72 UTF-8 bytes.' : 'Sign in to review hospital claims and policy evidence.'}</p>
      <label>Username<input name="username" required autoComplete="username" maxLength={64}
        pattern={register ? '[a-zA-Z0-9][a-zA-Z0-9._@\\-]{2,63}' : undefined} /></label>
      <label>Password<input type="password" name="password" required minLength={12}
        autoComplete={register ? 'new-password' : 'current-password'} /></label>
      {error && <p role="alert">{error}</p>}
      <button className="btn btn-primary" disabled={busy}>{busy ? 'Please wait…' : register ? 'Create reviewer' : 'Sign in'}</button>
    </form>
  )
}

export default function AuthGate({ children }) {
  const [staff, setStaff] = useState(undefined)
  const [adding, setAdding] = useState(false)
  const [message, setMessage] = useState('')
  useEffect(() => {
    let active = true
    function reset() {
      setStaff(null)
      setAdding(false)
      setMessage('')
    }
    window.addEventListener('staff-expired', reset)
    getJson('/api/auth/me').then(user => { if (active) setStaff(user) })
      .catch(() => { if (active) reset() })
    return () => {
      active = false
      window.removeEventListener('staff-expired', reset)
    }
  }, [])
  async function logout() {
    try {
      await postJson('/api/auth/logout', {})
      window.dispatchEvent(new Event('staff-expired'))
    } catch {
      setMessage('Sign out failed. Check your connection and retry.')
    }
  }
  if (staff === undefined) return <p role="status">Checking session…</p>
  if (!staff) return <main className="staff-login"><Credentials onSuccess={setStaff} /></main>
  return (
    <StaffContext.Provider value={staff}>
      <nav className="staff-bar" aria-label="Staff account">
        <strong>{staff.username} · {staff.role}</strong>
        {staff.role === 'ADMIN' && <button className="btn-ghost" onClick={() => {
          setMessage('')
          setAdding(!adding)
        }}><UserPlus size={16} />{adding ? 'Cancel' : 'Add reviewer'}</button>}
        <button className="btn-ghost" onClick={logout}><LogOut size={16} /> Sign out</button>
      </nav>
      {message && <p className="staff-note" role="status">{message}</p>}
      {adding && <Credentials register onSuccess={user => {
        setAdding(false)
        setMessage('Reviewer created for ' + user.username)
      }} />}
      {children(staff)}
    </StaffContext.Provider>
  )
}
