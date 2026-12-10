import { useEffect, useState } from 'react'
import { getJson, formatDateTime, formatBytes } from '../api.js'

export default function ReviewReport({ claim, history, lastAnswer }) {
  const [documents, setDocuments] = useState(null)

  useEffect(() => {
    let cancelled = false
    getJson(`/api/claims/${encodeURIComponent(claim.claimReference)}/documents`)
      .then((items) => { if (!cancelled) setDocuments(Array.isArray(items) ? items : []) })
      .catch(() => { if (!cancelled) setDocuments([]) })
    return () => { cancelled = true }
  }, [claim.claimReference])

  const latestDecision = history[history.length - 1]

  return (
    <section className="panel" aria-label="Review report">
      <div className="panel-head">
        <h2><span className="section-icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><path d="M14 2v6h6M9 13h6M9 17h6"/></svg></span>Review report</h2>
        <button className="btn btn-primary btn-sm" onClick={() => window.print()}>Print / Save as PDF</button>
      </div>
      <p className="faint">Generates a consolidated, print-friendly summary of this claim — metadata, documents, latest policy finding and the full decision audit trail.</p>

      <div className="report-sheet" aria-hidden="true">
        <h1>PolicyLens — Claim Review Report</h1>
        <p className="report-meta">Generated {new Date().toLocaleString()}</p>

        <h2>Claim</h2>
        <table>
          <tbody>
            <tr><th>Claim reference</th><td>{claim.claimReference}</td></tr>
            <tr><th>Review status</th><td>{claim.reviewStatus}</td></tr>
            <tr><th>Policy version ID</th><td>{claim.policyVersionId}</td></tr>
            <tr><th>Created</th><td>{formatDateTime(claim.createdAt)}</td></tr>
          </tbody>
        </table>

        <h2>Documents</h2>
        {documents && documents.length === 0 && <p>No documents uploaded.</p>}
        {documents && documents.length > 0 && (
          <table>
            <thead><tr><th>ID</th><th>Filename</th><th>Size</th><th>Uploaded</th></tr></thead>
            <tbody>
              {documents.map((doc) => (
                <tr key={doc.documentId}>
                  <td>{doc.documentId}</td>
                  <td>{doc.originalFilename}</td>
                  <td>{formatBytes(doc.fileSizeBytes)}</td>
                  <td>{formatDateTime(doc.uploadedAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}

        {lastAnswer && (
          <>
            <h2>Latest policy finding</h2>
            <p><strong>Q:</strong> {lastAnswer.question}</p>
            <p><strong>A ({lastAnswer.status?.replace('_', ' ')}):</strong> {lastAnswer.answer}</p>
            {lastAnswer.citations?.length > 0 && (
              <table>
                <thead><tr><th>Page</th><th>Heading</th><th>Excerpt</th></tr></thead>
                <tbody>
                  {lastAnswer.citations.map((c, i) => (
                    <tr key={i}>
                      <td>{c.pageNumber}</td>
                      <td>{c.heading || '—'}</td>
                      <td>{c.text}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </>
        )}

        <h2>Decision audit trail</h2>
        {history.length === 0 && <p>No decisions recorded.</p>}
        {history.length > 0 && (
          <table>
            <thead><tr><th>When</th><th>Decision</th><th>Reviewer</th><th>Reason</th></tr></thead>
            <tbody>
              {history.map((entry) => (
                <tr key={entry.id}>
                  <td>{formatDateTime(entry.decidedAt)}</td>
                  <td>{entry.decision}</td>
                  <td>{entry.reviewerId}</td>
                  <td>{entry.reason}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
        {latestDecision && (
          <p style={{ marginTop: 12 }}><strong>Current outcome:</strong> {latestDecision.decision} by {latestDecision.reviewerId}.</p>
        )}
      </div>

      <noscript><p>Enable JavaScript to preview the report.</p></noscript>
    </section>
  )
}