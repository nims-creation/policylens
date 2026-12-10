import { formatDateTime } from '../api.js'

const DECISION_CLASS = { APPROVE: 'status-approve', REJECT: 'status-reject', REQUEST_DOCUMENTS: 'status-request' }

export default function ReviewHistory({ history }) {
  return (
    <section className="panel" style={{ marginTop: 18 }}>
      <div className="panel-head">
        <h2><span className="section-icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round"><path d="M12 8v4l3 3"/><circle cx="12" cy="12" r="9"/></svg></span>Decision timeline</h2>
        <span className="hint">{history.length} recorded</span>
      </div>
      {history.length === 0 ? <p className="faint">No review decisions recorded yet.</p> : (
        <ul className="timeline">
          {history.map((entry) => (
            <li key={entry.id} className={`decision-${entry.decision}`}>
              <div className="timeline-head">
                <span className={`pill ${DECISION_CLASS[entry.decision] || ''}`}><span className="dot" />{entry.decision?.replace('_', ' ')}</span>
                <span className="reviewer">{entry.reviewerId}</span>
                {entry.decidedAt && <time dateTime={entry.decidedAt}>{formatDateTime(entry.decidedAt)}</time>}
              </div>
              {entry.reason && <p>{entry.reason}</p>}
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}