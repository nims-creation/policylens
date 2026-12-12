import { Files, FileText, ArrowUpRight } from 'lucide-react'
import { formatBytes } from '../api.js'
import { useEffect, useState } from 'react'
import DocumentUpload from './DocumentUpload.jsx'
import DocumentText from './DocumentText.jsx'
import ScanPage from './ScanPage.jsx'
import ClaimAmountComparison from './ClaimAmountComparison.jsx'

export default function ClaimDocuments({ claimReference, onDocuments }) {
  const [documents, setDocuments] = useState([])
  const [revision, setRevision] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const documentsUrl = `/api/claims/${encodeURIComponent(claimReference)}/documents`

  useEffect(() => {
    const controller = new AbortController()

    async function loadDocuments() {
      try {
        const response = await fetch(documentsUrl, {
          headers: { Accept: 'application/json' },
          signal: controller.signal,
        })

        if (!response.ok) {
          throw new Error(`Documents could not be loaded (HTTP ${response.status}).`)
        }

        const items = await response.json()

        if (!Array.isArray(items)) {
          throw new Error('Expected the API to return a list of documents.')
        }

        if (!controller.signal.aborted) {
          setDocuments(items)
          onDocuments(items)
        }
      } catch (err) {
        if (!controller.signal.aborted) {
          setError(err.message)
        }
      } finally {
        if (!controller.signal.aborted) {
          setLoading(false)
        }
      }
    }

    loadDocuments()

    return () => controller.abort()
  }, [documentsUrl, onDocuments])

  return (
    <section className="panel" aria-label="Claim documents">
      <div className="panel-head"><h2><span className="section-icon"><Files /></span>Documents</h2>
        {!loading && !error && <small>{documents.length} uploaded</small>}</div>
      {import.meta.env.VITE_PUBLIC_DEMO !== 'true' && !loading && !error && (
        <DocumentUpload documentsUrl={documentsUrl}
          onUploaded={saved => {
            const updated = [saved, ...documents]
            setDocuments(updated)
            onDocuments(updated)
          }} />
      )}

      {loading && <p role="status">Loading documents…</p>}
      {error && <p role="alert">{error}</p>}

      {!loading && !error && documents.length === 0 && (
        <p>No documents uploaded for this claim.</p>
      )}

      {documents.length > 0 && (
        <ul className="documents">
          {documents.map((document) => (
            <li key={document.documentId}>
              <div className="doc-heading">
                <FileText size={22} />
                <div><strong>{document.originalFilename}</strong><small>{formatBytes(document.fileSizeBytes)}</small></div>
              <a
                href={`${documentsUrl}/${encodeURIComponent(document.documentId)}/content`}
                target="_blank"
                rel="noreferrer"
                aria-label={`Open document: ${document.originalFilename}`}
              >
                {document.contentType.startsWith('image/') ? 'Download photo' : 'Open PDF'} <ArrowUpRight size={15} />
              </a></div>
              <ScanPage url={`${documentsUrl}/${encodeURIComponent(document.documentId)}`} photo={document.contentType.startsWith("image/")} onSaved={() => setRevision(value => value + 1)} />
              {!document.contentType.startsWith('image/') && <DocumentText
                textUrl={`${documentsUrl}/${encodeURIComponent(document.documentId)}/text`}
              />}
            </li>
          ))}
        </ul>
      )}

      {documents.length >= 2 && (
        <ClaimAmountComparison
          key={revision}
          claimReference={claimReference}
          documents={documents}
        />
      )}
    </section>
  )
}