import { ArrowRight } from 'lucide-react'
import { usePolicyCatalog } from '../usePolicyCatalog.js'

export default function PolicyPicker({ disabled }) {
  const { items, error, refresh } = usePolicyCatalog()
  const active = items?.filter(item => item.active) ?? []
  const insurers = [...new Set(active.map(item => item.insurerName))].sort()
  if (error) return <div role="alert">Could not load policies. <button type="button" onClick={refresh}>Retry</button></div>

  return (
    <>
      <label>Policy edition
        <select name="policyVersionId" required disabled={disabled || !active.length} defaultValue="">
          <option value="" disabled>{!items ? 'Loading…' : active.length ? 'Select an active policy' : 'No active policies'}</option>
          {insurers.map(name => (
            <optgroup key={name} label={name}>
              {active.filter(item => item.insurerName === name).map(item => (
                <option key={item.id} value={item.id}>
                  {name} · {item.productName} · {item.versionReference}
                </option>
              ))}
            </optgroup>
          ))}
        </select>
      </label>
      <button type="submit" disabled={disabled || !active.length}>
        {disabled ? 'Loading…' : 'Create claim'} <ArrowRight size={17} />
      </button>
    </>
  )
}
