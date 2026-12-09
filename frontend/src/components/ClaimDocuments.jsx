import { useEffect, useState } from 'react'
import DocumentUpload from './DocumentUpload.jsx'
import DocumentText from './DocumentText.jsx'
import ScanPage from './ScanPage.jsx'
import ClaimAmountComparison from './ClaimAmountComparison.jsx'

export default function ClaimDocuments({ claimReference }) {
  const [documents, setDocuments] = useState([])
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
  }, [documentsUrl])

  return (
    <section className="panel" aria-label="Claim documents">
      <h2>Documents</h2>
      {import.meta.env.VITE_PUBLIC_DEMO !== 'true' && !loading && !error && (
        <DocumentUpload documentsUrl={documentsUrl}
          onUploaded={saved => setDocuments(current => [saved, ...current])} />
      )}

      {loading && <p role="status">Loading documents…</p>}
      {error && <p role="alert">{error}</p>}

      {!loading && !error && documents.length === 0 && (
        <p>No documents uploaded for this claim.</p>
      )}

      {documents.length > 0 && (
        <ul>
          {documents.map((document) => (
            <li key={document.documentId}>
              {document.originalFilename}{' — '}
              <a
                href={`${documentsUrl}/${encodeURIComponent(document.documentId)}/content`}
                target="_blank"
                rel="noreferrer"
                aria-label={`Open PDF: ${document.originalFilename}`}
              >
                Open PDF
              </a>
              <ScanPage url={`${documentsUrl}/${encodeURIComponent(document.documentId)}/scan`} />
              <DocumentText
                textUrl={`${documentsUrl}/${encodeURIComponent(document.documentId)}/text`}
              />
            </li>
          ))}
        </ul>
      )}

      {documents.length >= 2 && (
        <ClaimAmountComparison
          claimReference={claimReference}
          documents={documents}
        />
      )}
    </section>
  )
}