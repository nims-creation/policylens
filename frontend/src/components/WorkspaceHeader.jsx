import { useEffect, useRef } from 'react'
import { CircleHelp, FileSearch, Files, BookOpenCheck, ClipboardCheck, X, ShieldCheck, Activity } from 'lucide-react'

const steps = [
  [Files, 'Compare documents', 'Select the hospital bill and claim form to check the amount requested against the bill.'],
  [BookOpenCheck, 'Check policy evidence', 'Ask a coverage question and open the cited page to verify the answer.'],
  [ClipboardCheck, 'Record a decision', 'Request documents, approve or reject with a reason, then save the review report.'],
]

export function WorkspaceHeader({ publicDemo }) {
  const guide = useRef(null)
  return (
    <header className="masthead">
      <span className="brand"><span className="logomark"><FileSearch size={24} /></span>PolicyLens</span>
      <div className="utilities">
        {publicDemo && <span className="demo-label">Synthetic demo</span>}
        <button className="help" onClick={() => guide.current.showModal()}><CircleHelp size={17} /> Review guide</button>
      </div>
      <dialog ref={guide} aria-labelledby="guide-title">
        <div className="panel-head">
          <h2 id="guide-title">How to review a claim</h2>
          <button className="icon-btn" aria-label="Close guide" onClick={() => guide.current.close()}><X size={20} /></button>
        </div>
        {steps.map(([Icon, title, detail]) => <div className="step" key={title}>
          <Icon size={22} /><div><strong>{title}</strong><p>{detail}</p></div>
        </div>)}
      </dialog>
    </header>
  )
}

export function GlassFolder() {
  const artwork = useRef(null)

  useEffect(() => {
    const scene = artwork.current
    const panel = scene.closest('.intake')
    const motion = window.matchMedia('(prefers-reduced-motion: no-preference) and (any-hover: hover)')

    function tilt(event) {
      if (!motion.matches || event.pointerType !== 'mouse') return
      const bounds = panel.getBoundingClientRect()
      const x = (event.clientX - bounds.left) / bounds.width - 0.5
      const y = (event.clientY - bounds.top) / bounds.height - 0.5
      scene.style.setProperty('--turn', `${x * 22}deg`)
      scene.style.setProperty('--pitch', `${-y * 16}deg`)
      scene.style.setProperty('--glint', `${50 + x * 85}%`)
    }

    function reset() {
      for (const name of ['--turn', '--pitch', '--glint']) scene.style.removeProperty(name)
    }

    panel.addEventListener('pointermove', tilt)
    panel.addEventListener('pointerleave', reset)
    panel.addEventListener('pointercancel', reset)
    motion.addEventListener('change', reset)
    return () => {
      panel.removeEventListener('pointermove', tilt)
      panel.removeEventListener('pointerleave', reset)
      panel.removeEventListener('pointercancel', reset)
      motion.removeEventListener('change', reset)
    }
  }, [])

  return (
    <div ref={artwork} className="illustration" aria-hidden="true">
      <div className="orbit" />
      <div className="folder-scene">
        <div className="folder">
          <div className="folder-back" />
          <div className="sheet rear" />
          <div className="sheet"><Activity size={46} /><i /><i /><i /></div>
          <div className="folder-front"><span>+</span></div>
        </div>
        <div className="seal"><ShieldCheck size={52} strokeWidth={1.6} /></div>
      </div>
    </div>
  )
}

export function ReviewSteps() {
  return <div className="steps">{steps.map(([Icon, title, detail]) =>
    <div className="step" key={title}><Icon size={22} /><div><strong>{title}</strong><p>{detail}</p></div></div>)}</div>
}
