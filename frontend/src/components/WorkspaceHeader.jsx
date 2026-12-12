import { useRef } from 'react'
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
  return (
    <div className="illustration" aria-hidden="true">
      <div className="orbit" />
      <div className="folder">
        <div className="folder-back" />
        <div className="sheet rear" />
        <div className="sheet"><Activity size={46} /><i /><i /><i /></div>
        <div className="folder-front"><span>+</span></div>
      </div>
      <div className="seal"><ShieldCheck size={52} strokeWidth={1.6} /></div>
    </div>
  )
}

export function ReviewSteps() {
  return <div className="steps">{steps.map(([Icon, title, detail]) =>
    <div className="step" key={title}><Icon size={22} /><div><strong>{title}</strong><p>{detail}</p></div></div>)}</div>
}
