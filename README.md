# PolicyLens

**A hospital reimbursement review workspace that connects claim amounts, source documents and policy clauses.**

[Problem](#problem-statement) · [Try the demo](#run-the-demo) · [Architecture](#system-architecture) · [System design](#system-design) · [Local development](#local-development) · [Import policies](#import-a-policy-and-index-the-full-pdf) · [API](#api-reference) · [Evaluation](#testing-and-evaluation) · [Deployment](#deployment-and-production-readiness)

| Review task | What the reviewer can inspect |
| --- | --- |
| Reconcile a claim | Billed total, claimed total, signed difference and source pages |
| Check a rule | Policy edition, clause heading, page number and quoted passage |
| Resolve uncertainty | Original file, unreadable fields, manual corrections and requests for evidence |
| Record an outcome | Reviewer ID, reason, decision and timestamp |

> **Project status** — Working portfolio application with a restricted synthetic demo and a private development API. Use fictional patient data. Staff sign in to the private workspace. The application does not settle payments or establish eligibility for a real patient.

## Problem statement

A hospital reimbursement claim brings together documents written for different purposes. The hospital bill says what the hospital charged. The claim form says what the patient requested. The policy wording describes general benefits and exclusions. A separate individual Policy Schedule may specify the patient's limits. Each document answers a different question.

Consider the two [sample documents](src/main/resources/demo/) included in this repository. A reviewer opens the final bill and sees **₹24,800**. The claim form requests **₹28,400**. The difference is easy to calculate. The difficult part is deciding what the difference means. A receipt might be missing, a total could have been copied incorrectly, or a scan might be hard to read. The two amounts alone cannot establish which explanation is true.

Now suppose the patient asks whether a room-rent deduction applies. The reviewer can look up the general rule in the policy wording, but the exact daily limit may only appear in the individual schedule. A fluent answer that invents a limit could mislead the reviewer even if it quotes a real clause.

PolicyLens separates the review into three questions.

1. **What do the documents say?** Extract the amounts, show their sources and let the reviewer correct a reading after checking the original.
2. **What does the applicable policy say?** Search the edition attached to this claim. Return supporting passages or report insufficient evidence.
3. **What should happen next?** A reviewer can request the missing evidence, approve or reject. Each action requires a reason.

For this example, a reasonable next action is to request an itemized bill or receipts explaining the **₹3,600** difference. The difference alone is neither a fraud finding nor a payout calculation.

## Run the demo

Choose this path to explore the complete synthetic case. For uploads, manual corrections, indexing and batch work, use [local development](#local-development).

**Prerequisites** — Git, Docker with Compose, a Gemini API key and a chat model available to your account that supports PDF input and streaming. The image builds the frontend and backend. You do not need a separate judge provider.

1. Clone [the repository](https://github.com/nims-creation/policylens) and open its root directory. Create a local `.env` beside [compose.demo.yaml](compose.demo.yaml). Replace the three placeholders below. Keep this file out of Git.

   ```dotenv
   POLICYLENS_DB_PASSWORD=replace_with_a_unique_local_password
   SPRING_AI_GOOGLE_GENAI_API_KEY=replace_with_your_private_key
   POLICYLENS_CHAT_MODEL=replace_with_your_tested_chat_model_id
   ```

2. Build the application and start the data services.

   ```sh
   docker compose -f compose.demo.yaml build app
   docker compose -f compose.demo.yaml up -d postgres qdrant
   ```

3. Prepare the index. This command runs migrations, registers the bundled policy, checks or creates the vector collection and embeds **page 12**. It uses Gemini quota. Wait for a successful exit before starting the app.

   ```sh
   docker compose -f compose.demo.yaml run --rm prepare
   docker compose -f compose.demo.yaml up -d app
   docker compose -f compose.demo.yaml ps
   ```

4. Open [localhost:8081](http://localhost:8081) and select **Open demo claim**. The frontend and API share one origin.

### Five-minute walkthrough

| Step | Action | Expected behavior |
| --- | --- | --- |
| 1 | Select `hospital-bill.pdf` as the bill and `claim-form.pdf` as the form. | Both files belong to the session's synthetic claim. |
| 2 | Select **Compare amounts**. | `MISMATCH` with ₹28,400 − ₹24,800 = **+₹3,600**. |
| 3 | Select **Explain comparison**. | An explanation streams into the UI. Compare it with the numeric evidence. |
| 4 | Ask “What conditions apply to Home Health Care under section 1.2?” | Inspect the page 12 citation for prior authorization and daily signed records. |
| 5 | Ask “What is this patient's exact daily room-rent limit in rupees?” | Expect `INSUFFICIENT_EVIDENCE` with no citations. The demo has no individual schedule. |
| 6 | Request documents with a reviewer label and reason. | The claim moves to `IN_REVIEW` and the action appears in history. |

A final approval or rejection closes the review. To stop the demo while preserving its volumes, run `docker compose -f compose.demo.yaml down`.

## System architecture

PolicyLens runs the claim, document, policy and batch modules in one Spring Boot application. The browser talks to that application. PostgreSQL holds the review record, document storage holds the source bytes, and Qdrant holds searchable policy passages.

```mermaid
flowchart LR
    UI["React reviewer workspace"] -->|HTTP and SSE| API["Spring Boot WebFlux"]
    Host["MCP host"] -->|stdio| MCP["Read-only Node tools"]
    MCP -->|HTTP| API
    API -->|JPA and JDBC| DB[("PostgreSQL")]
    API -->|Original files| FS["Document storage and policy PDFs"]
    API -->|Search and upsert| Q[("Qdrant")]
    API -->|Chat, scans and embeddings| AI["Gemini"]
```

### Technology choices

| Component | Responsibility and trade-off |
| --- | --- |
| React 19, JSX, Vite | One reviewer workspace for documents, comparisons, cited answers and review actions. The Vite proxy forwards local API requests to port 8081. |
| Java 21, Spring Boot 3.5.16, WebFlux | HTTP endpoints and server-sent events. Blocking JPA, JDBC and PDF work still needs worker threads. The comparison controller uses `boundedElastic` to keep this work off the event loop. |
| PostgreSQL 16, JPA, JDBC, Flyway | Relational ownership, transactions, history and queued work. Flyway versions schema changes and Hibernate validates the resulting schema. |
| PDFBox 3.0.8 | Reads embedded PDF text. A photographed page may have no text layer. |
| Spring AI 1.1.8 and Gemini | ChatClient powers explanations, cited answers and structured scans. Separate HTTP clients call the embedding API for passages and questions. |
| Qdrant v1.20.3 | Stores 3,072-dimensional cosine vectors in `policy_chunks_v1`. Keeping a separate index requires explicit preparation and reconciliation when source material changes. |
| Node 24 and MCP | Optional local tool server. The reviewer UI works without it. |

See [pom.xml](pom.xml), [frontend dependencies](frontend/package.json), [MCP dependencies](mcp/package.json) and [development infrastructure](compose.yaml) for exact settings.

## System design

### 1. Document intake and amount comparison

A claim references a single policy version. An upload attaches to a claim and receives its own document ID. The [storage service](src/main/java/io/github/nimscreation/policylens/document/storage/LocalDocumentStorage.java) assigns a separate storage key. The upload service registers cleanup for a rolled-back database transaction. The database and filesystem do not share an atomic commit.

```mermaid
flowchart TD
    A["Select bill and claim form"] --> B["Check both IDs against the claim"]
    B --> C["Parse PDF text for each role"]
    C --> D{"Latest reviewer entry?"}
    D -->|Same role| E["Use verified amount and page"]
    D -->|None| F["Use parsed amount if available"]
    D -->|Different role| G["NEEDS_REVIEW"]
    E --> H{"Both amounts available?"}
    F --> H
    H -->|No| G
    H -->|Yes| I["Subtract billed from claimed using BigDecimal"]
    I --> J["MATCH or MISMATCH"]
```

**Comparison is deterministic.** It requires two distinct positive document IDs. A positive difference means the requested amount exceeds the bill. A negative value means the patient requested less. An unavailable amount produces a null difference. Neither outcome changes the claim's review status.

**Scanning is a separate reviewer action.** In private mode, open **Read scanned page with Gemini**, select the role and page, then choose **Extract fields**. The role-aware scan first checks for a usable amount and bill number in the PDF text. If either is missing, it sends the selected page to Gemini. A JPG or PNG is treated as page one. The original photo, including embedded metadata, is sent when scanned. Strip location metadata before testing.

The scan shows the bill number, amount and line-item sum check. `NOT_CHECKED` means a usable breakdown was unavailable. A matching sum can still come from incorrectly transcribed digits. Inspect the original, enter or correct the values, confirm and **Save verified amount**. Run the comparison again. The model's draft alone never overrides the comparison. Manual entry is available without a scan.

### 2. Policy retrieval and cited answers

Retrieval-augmented generation (RAG) supplies relevant wording to the answer model. The demo indexes one page of one edition. Questions outside that scope may require additional pages or documents.

```mermaid
sequenceDiagram
    participant R as Reviewer
    participant A as PolicyLens
    participant P as PostgreSQL
    participant G as Gemini
    participant Q as Qdrant
    R->>A: Ask a question about a claim
    A->>P: Resolve claim reference
    P-->>A: Policy version ID
    A->>G: Embed the question
    G-->>A: Query vector
    A->>Q: Search with policy version filter
    Q-->>A: Up to 12 candidates
    A->>A: Rerank and keep up to 3
    alt No passages
        A-->>R: Insufficient evidence
    else Passages available
        A->>G: Question and numbered passages
        G-->>A: Answer and source numbers or abstention
        A->>A: Validate source numbers and construct citations
        A-->>R: Answer with evidence or abstention
    end
```

- **Indexing.** PDFBox reads the wording. The chunker splits a page at recognized numbered headings and titled Roman-numeral clauses. Each point carries the edition, policy ID, page, chunk number, heading and text. Both indexing and queries use `gemini-embedding-2`.
- **Repeatability.** Point IDs derive from policy ID, edition, page and chunk number. Re-indexing the same chunks upserts the same IDs. If a page loses chunks, reconcile old points separately. Register changed wording under a new edition.
- **Ranking.** [PolicyReranker](src/main/java/io/github/nimscreation/policylens/policy/service/PolicyReranker.java) adds a lexical bonus to the vector score. A query term in the heading contributes twice as much as a body-only match. The service returns up to three passages.
- **Grounding.** The server builds citations from retrieved passages and rejects invalid source numbers. A valid source number confirms provenance. A reviewer must still check whether the passage supports the answer.
- **Streaming.** The comparison explanation uses a separate SSE endpoint. It sends numeric evidence to the model and emits `token`, then `done` or `failed`. The claim policy answer endpoint returns JSON.

### 3. Review state and concurrency

```mermaid
stateDiagram-v2
    [*] --> NEW
    NEW --> IN_REVIEW: Request documents
    IN_REVIEW --> IN_REVIEW: Request more documents
    NEW --> REVIEWED: Approve or reject
    IN_REVIEW --> REVIEWED: Approve or reject
    REVIEWED --> [*]
```

`REVIEWED` means the review is closed. Read the latest decision to distinguish approval from rejection. [ClaimReviewService](src/main/java/io/github/nimscreation/policylens/claim/service/ClaimReviewService.java) locks the claim row and writes the status and history in one transaction. Replaying the latest identical decision, reviewer and reason is a no-op. A conflicting decision on a closed claim returns HTTP 409. The verified-amount endpoint also rejects changes after closure.

The API permits a direct final decision from `NEW`. It does not require the reviewer to run the comparison or resolve every discrepancy first. Teams needing mandatory review gates should enforce them in the backend.

### 4. Data model

```mermaid
erDiagram
    POLICY_VERSIONS ||--o{ CLAIMS : governs
    POLICY_VERSIONS ||--o| POLICY_SOURCES : stores
    POLICY_SOURCES ||--|| POLICY_INDEX_JOBS : tracks
    CLAIMS ||--o{ CLAIM_DOCUMENTS : owns
    CLAIM_DOCUMENTS ||--o{ VERIFIED_DOCUMENT_AMOUNTS : records
    CLAIMS ||--o{ CLAIM_REVIEW_DECISIONS : tracks
    CLAIMS ||--o| DEMO_VISITORS : assigned
    COMPARISON_BATCHES ||--|{ COMPARISON_JOBS : contains
```

| Record | What to look for when debugging |
| --- | --- |
| `policy_versions` | Insurer, product and version reference identify one edition. `document_key` identifies either a bundled PDF under `policies/` or a managed snapshot by hash. |
| `policy_sources`, `policy_index_jobs`, `policy_index_permit` | PDF snapshots, durable batch checkpoints and one shared worker lease. |
| `claims` | An internal ID joins records. The unique `claim_reference` is the identifier used in reviewer URLs. |
| `claim_documents` | Claim ID, original filename, storage key, media type, byte count and upload timestamp. Back up the referenced files with the database. |
| `verified_document_amounts` | Role, page, amount, optional bill number, reviewer and time. The newest entry by ID for the document wins. |
| `claim_review_decisions` | Request or final decision, reason, reviewer and timestamp. This is separate from correction history. |
| `comparison_batches` and `comparison_jobs` | Original JSON input and ordered jobs. Jobs hold claim references and document IDs as inputs, without foreign keys to those records. |
| `demo_visitors` and `demo_usage` | Session-to-claim mapping and daily usage counters. |

[Flyway migrations V1–V9](src/main/resources/db/migration) define the schema. Add a new migration for schema changes and keep applied migrations intact.

### 5. Batch processing and external tools

A private client submits 1–1,000 comparison requests under a UUID. An identical retry reuses the batch. Reusing its UUID with different input returns HTTP 409. The [worker](src/main/java/io/github/nimscreation/policylens/batch/ComparisonBatchWorker.java) processes up to 32 jobs per pass with a default two-second delay between passes. Each job runs in its own transaction. PostgreSQL `FOR UPDATE SKIP LOCKED` lets other workers pick different jobs.

Poll the same batch URL for ordered results. Pending rows show `PENDING`. Completed rows carry a comparison status, `NOT_FOUND` or `READ_ERROR`. A completed job stores a snapshot. Use a new UUID to compare again after a correction. Multiple workers need access to the same document bytes.

The [MCP server](mcp/server.mjs) exposes three read-only tools over standard input and output. An MCP host can run `node server.mjs` from `mcp/` after `npm ci`. Supply the [staff API credentials](#staff-access) in the host environment.

| Tool | Function |
| --- | --- |
| `lookup_claim` | Read claim metadata and status |
| `compare_claim_amounts` | Compare two documents belonging to the claim |
| `read_policy_page` | Fetch the source wording for a page |

For the optional [Gemini CLI assistant](mcp/assistant.mjs), set `POLICYLENS_BASE_URL` to a trusted private backend and export `POLICYLENS_CHAT_MODEL` and `SPRING_AI_GOOGLE_GENAI_API_KEY` in the CLI environment. From `mcp/`, run `node assistant.mjs <claim-reference> "What is the current review status?"` after replacing the reference. No tool can approve a claim.

## Local development

Use this mode for code changes, original uploads, corrections, live evaluations and batch requests. Stop the demo app first if it occupies port 8081. The two Compose projects use separate data volumes.

### Start the private workspace

1. Install JDK 21, Node 24 with npm and Docker Compose. Clone the repository and open the root `pom.xml` in IntelliJ. The Maven wrapper is included.
2. Create the local `.env` described in [Run the demo](#run-the-demo). Start the development services with `docker compose up -d postgres qdrant`. PostgreSQL is on `127.0.0.1:5433` with database and username `policylens`. Qdrant HTTP is on `127.0.0.1:6333` and gRPC on `6334`.
3. In IntelliJ, run [PolicylensApplication](src/main/java/io/github/nimscreation/policylens/PolicylensApplication.java) with the repository root as its working directory. Load the environment variables below in the run configuration. Compose reads `.env` for substitution. A separately launched JVM needs its own environment.
4. Start the API with no demo profile active. Wait for Flyway and application startup. Alternatively, with the same environment set in your terminal, run `sh mvnw spring-boot:run` on macOS/Linux or `.\mvnw.cmd spring-boot:run` on Windows.
5. In pgAdmin, connect to the development database and execute [seed_hdfc_optima_secure.sql](dev/sql/seed_hdfc_optima_secure.sql). Save the returned policy ID. Database-generated IDs differ across machines.
6. From `frontend/`, run `npm ci`, then `npm run dev`. Open the URL printed by Vite, typically [localhost:5173](http://localhost:5173). Leave `VITE_PUBLIC_DEMO` unset. Sign in as `admin` with your bootstrap password. Select **New claim**, enter the policy ID and upload both [synthetic PDFs](src/main/resources/demo/). Verify the ₹3,600 difference before indexing.

| Private JVM variable | Value or purpose |
| --- | --- |
| `POLICYLENS_ADMIN_PASSWORD` | First private startup only. Choose a unique password with at least 12 characters and at most 72 UTF-8 bytes. |
| `SERVER_PORT` | `8081`, matching [Vite's proxy](frontend/vite.config.js) |
| `SERVER_ADDRESS` | Use `127.0.0.1` for local-only access |
| `POLICYLENS_DB_PASSWORD` | Same password used when creating the development PostgreSQL volume |
| `SPRING_AI_GOOGLE_GENAI_API_KEY` | Server-side Gemini key |
| `SPRING_AI_GOOGLE_GENAI_CHAT_OPTIONS_MODEL` | Set to the actual chat model ID. Demo Compose maps `POLICYLENS_CHAT_MODEL` to this variable automatically. |
| `POLICYLENS_QDRANT_BASE_URL` | `http://127.0.0.1:6333` |
| `POLICYLENS_STORAGE_ROOT` | Optional writable directory. Defaults to `policylens-data/documents` under the JVM user's home. |

### Staff access

Flyway V9 adds staff accounts. On first startup the private server hashes the bootstrap password with BCrypt and creates `admin`. Remove `POLICYLENS_ADMIN_PASSWORD` from your local environment after successful sign-in and keep the password in a password manager. Setting it again cannot reset an existing account. An empty database without a bootstrap password stays locked until you configure one and restart.

Use **Add reviewer** as admin to create staff accounts. Usernames are lowercase, 3–64 characters, begin with a letter or digit and may contain dots, underscores, @ and hyphens. Both roles share all claims, documents, review actions, batch operations and policy lookups. Only admins can register reviewers or change the policy catalog. Private review decisions and verified amounts always record the signed-in username. The synthetic public demo keeps its own visitor sessions and disables staff endpoints.

For Postman, keep cookies enabled and use the same origin throughout.

1. GET `/api/auth/csrf`. Copy the returned `token` into the `X-CSRF-TOKEN` header for every write, including login.
2. POST `/api/auth/login` with JSON fields `username` and `password`. Keep the updated session and HttpOnly JWT cookies. GET `/api/auth/me` returns your username and role.
3. Admins can POST the same fields to `/api/auth/register` to create a reviewer. POST `/api/auth/logout` to end the session. Fetch a fresh CSRF token before signing in again.

Private sessions expire after 30 minutes. Restarting the server clears the signing key and sessions. Use a single instance for local testing. For remote access use HTTPS, verify secure cookies at the proxy and restrict access to trusted users. Continue using synthetic data.

For MCP and live evaluations, supply `POLICYLENS_API_USER` and `POLICYLENS_API_PASSWORD` to the client process. Use a reviewer account for ordinary reads and admin credentials only for catalog mutations. Keep secrets out of source control, frontend variables and chat. Node users can add these two entries to the ignored root `.env` and run `node --env-file=.env dev/eval/policy-isolation.mjs check` from the repository root once both sample policies are registered. Python reads exported environment variables. Never point the client at an untrusted server.

### Import a policy and index the full PDF

In the private workspace, open **Manage policies**. Select or enter an insurer, enter the product and version reference, then drop a PDF or browse for it. Choose **Upload and index**. While work is queued, running or waiting for a retry, the library checks progress every three seconds. If a job fails, resolve the reported issue and choose **Retry indexing**. If the list fails to load, use **Refresh**.

Check skipped pages before selecting **Activate**. **Workspace → New claim** lists active editions grouped by insurer. Deactivating an edition removes it from new claim selection. **Index full PDF** on a bundled edition disables it until indexing finishes and you activate it again. The public demo hides these controls.

Use the private API on a trusted machine. Keep the demo's single-page setup for a low-quota walkthrough. Full indexing sends each nonblank page's chunks to the embedding provider. Check that you have permission to process the wording. Do not upload patient schedules or submit claim documents here.

**Postman example** — Start with a short synthetic policy PDF. Choose POST and enter `http://127.0.0.1:8081/api/policy-versions`. Set these three fields under **Params**.

| Key | Synthetic example |
| --- | --- |
| `insurerName` | Example Health |
| `productName` | Hospital Cover |
| `versionReference` | DEMO-2026-V1 |

Under **Body → form-data**, create one key named `file`, set its type to **File** and choose the PDF. Let Postman set the multipart boundary. Metadata goes in the query because the application accepts one multipart part. The endpoint accepts an unlocked text PDF up to 10 MiB, 500 pages and five million extracted characters. Pages without text are skipped, and a PDF without any usable text is rejected. Policy ingestion does not perform OCR.

A successful upload returns HTTP 202 with an edition ID. Save it as `{id}` for the following requests. Paths below are relative to `http://127.0.0.1:8081/api/policy-versions`.

| Method | Suffix | Purpose |
| --- | --- | --- |
| GET | none | List insurers, products, editions, activation and job status. |
| GET | `/{id}` | Poll state, completed and total pages, skipped pages, indexed chunks, consecutive failures, next attempt and last error. |
| POST | `/{id}/index` | One-time full import of an existing filesystem edition marked EXTERNAL. No body. This deactivates it for new claims until explicitly reactivated. |
| POST | `/{id}/retry` | Resume a FAILED job from the last confirmed batch after fixing the cause. No body. |
| PUT | `/{id}/active?active=true` | Enable new claims once the import is READY. Review skipped pages and sample citations first. |
| PUT | `/{id}/active?active=false` | Stop accepting new claims. Existing claim lookups still work. This does not cancel indexing or delete vectors. |

The original PDF and page text are stored in PostgreSQL for managed editions. A repeated insurer, product and edition combination or identical managed file returns 409. Use a new edition for revised wording. Existing filesystem records remain available until explicitly imported. A job in progress may expose partial results through direct policy queries or older claims. Do not assume full coverage before READY. Keep single-page indexing separate from an ongoing job.

**Progress and recovery** — A private scheduled worker claims one batch at a time using a database-wide permit. It checks or creates the Qdrant collection, processes up to eight chunks from one page and records progress only after Qdrant confirms the upsert. Stable point IDs make replay safe if the process exits after a write. A two-minute lease allows recovery from a crash. Page progress is `completedPages / totalPages`, including skipped pages. Inspect `indexedChunks` for progress within a page.

Jobs move from QUEUED to RUNNING and back to QUEUED between batches. Temporary failures move to RETRY_WAIT with up to three automatic retries. HTTP 429 also pauses other automatic jobs and respects numeric Retry-After values up to one day. Permanent HTTP errors such as 400 move directly to FAILED. The default delay is ten seconds between successful nonempty batches. Set `policylens.ingestion.delay-seconds` to adjust pacing or `POLICYLENS_INGESTION_ENABLED=false` to pause the worker before startup. These controls do not cover chat, manual indexing or interactive search. Free-tier limits vary.

#### Interactive provider failures

The Gemini API-key configuration uses one SDK attempt. Spring AI retries synchronous chat calls up to twice with exponential backoff and jitter. The SDK timeout is 25 seconds per call. Policy answer generation still has a 45-second outer deadline. A partial SSE explanation is never restarted automatically.

Interactive query embeddings, Qdrant reads and manual page embeddings retry at the failed stage using nonblocking timers. Each stage allows at most three attempts, with per-attempt / total budgets of 12 / 30 seconds, 4 / 10 seconds and 18 / 45 seconds respectively. WebClient honours numeric and HTTP-date Retry-After delays of up to five seconds. Longer or invalid delays end the request immediately. Synchronous chat uses its own backoff because the SDK exception exposes the status code.

Eligible failures include HTTP 408, 429, 500, 502, 503 and 504, connection refusals and recognized socket or request timeouts. Retries may consume additional quota. Invalid credentials, malformed model output and citation validation failures do not trigger this policy. Scheduled indexing retains its separate queue. Claim mutations and vector writes are outside the interactive retry loop.

Policy endpoints return 429 when rate limited, 504 on timeout and 502 for other provider failures. The assistant keeps the question in the form. Check quota before retrying repeated 429s. A failed service call cannot establish missing policy evidence.


On a disposable private database, start with the worker disabled and run `node --test dev/eval/policy-catalog.test.mjs`. The test leaves a queued synthetic import behind. Discard the test database before enabling live provider calls.

### Prepare private policy search for a single page

Use Postman against the private services. Replace `{id}` with the policy version ID returned by the seed query. For an existing filesystem edition, the [bundled wording](policies/hdfc-ergo/optima-secure/HDFHLIP26058V082526/wording.pdf) must be accessible from the app's working directory.

| Order | Request | What to check |
| --- | --- | --- |
| 1 | `GET http://127.0.0.1:6333/collections/policy_chunks_v1` | Look for size 3072 and Cosine distance. If the collection is absent, create it with step 2. Preserve existing data if the configuration differs. |
| 2 | `PUT http://127.0.0.1:6333/collections/policy_chunks_v1` | Send raw JSON `{"vectors":{"size":3072,"distance":"Cosine"}}` only for a missing collection. |
| 3 | `GET http://127.0.0.1:8081/api/policy-versions/{id}/pages/12/chunks` | Confirm the expected edition and the Home Health Care heading. |
| 4 | `POST http://127.0.0.1:8081/api/policy-versions/{id}/pages/12/index` | No body. Wait for the embedding and upsert operation to finish. |
| 5 | `POST http://127.0.0.1:8081/api/policy-versions/{id}/search` | Send raw JSON `{"question":"What records are required for Home Health Care?"}`. Inspect the returned edition, heading and text. |

Repeat the indexing step for each additional page you intend to search. Creating a policy row alone does not index its contents.

### Compare two insurers on a small indexing budget

Use the private profile and an isolated development database. Keep the HDFC setup above. The [Star Health downloads page](https://www.starhealth.in/downloads/) links to the [Star Comprehensive wording](https://d28c6jni2fmamz.cloudfront.net/Policy_Star_Comprehensive_Insurance_Policy_V_21_3a414ab104.pdf). The pinned PDF has UIN `SHAHLIP26044V092526`. Its cover shifts printed page 8 to PDF page 9. The application preserves the original column order for that exact file by SHA-256.

1. From the repository root run `node dev/policies/prepare-star.mjs` with Node 24. Alternatively append a quoted local path to the downloaded PDF. The script verifies the file before writing it, refuses to overwrite different bytes and leaves it out of Git.
2. Run [seed_star_comprehensive.sql](dev/sql/seed_star_comprehensive.sql) in the same PostgreSQL database as the API. The row starts inactive. Repeating the seed preserves its state. Avoid uploading the same edition through the dashboard.
3. Run `node dev/eval/policy-isolation.mjs check` against the running API. This reads both sample pages without embedding calls. The script resolves IDs by UIN and stops on missing or ambiguous editions. Override the default API origin with `POLICYLENS_BASE_URL` if needed.
4. For live retrieval, confirm the Qdrant collection exists and HDFC page 12 is already indexed. Run `node dev/eval/policy-isolation.mjs index-star` once. This sends only Star page 9 to the embedding provider and writes its vectors. Leave this partial edition inactive. The dashboard's **Index full PDF** launches a separate full job.
5. Run `node dev/eval/policy-isolation.mjs search` to send the same room-rent question to each policy search endpoint. This uses two query embeddings. Each result must match the selected edition, page, chunk, heading and text. Empty results fail. Stop on quota errors and check provider usage before retrying.

Run `node --test dev/eval/policy-isolation.test.mjs` for offline checks of the verifier. These tests use synthetic hits. A successful live check establishes source consistency only for the returned samples. It does not measure answer accuracy, interpret coverage or validate the entire policy.


## API reference

Private base URL is `http://127.0.0.1:8081`. In the table, `C` stands for `/api/claims/{claimReference}` and `P` for `/api/policy-versions/{policyVersionId}`. Use returned IDs from your own instance. Send JSON unless the row specifies multipart.

| Method and path | Input or result |
| --- | --- |
| `POST /api/claims` | Send `policyVersionId` as a number. Save the returned `claimReference`. |
| `GET C` | Read the current review status and policy version. |
| `POST C/documents` · `GET C/documents` | Upload one multipart field named `file` or list documents. The UI accepts PDF, JPG and PNG up to 10 MiB. Photos are limited to 16 megapixels. |
| `GET C/documents/{id}/content` · `GET C/documents/{id}/text` | Download the original or read PDF page text. Photos return an empty text list. |
| `GET C/documents/{id}/bill-fields` · `GET C/documents/{id}/claim-form-fields` | Inspect parsed fields for the selected document role. |
| `POST C/documents/{id}/scan?page=1&role=BILL` | Use `BILL` or `FORM` for text-first extraction. Omitting the role requests a model scan directly. |
| `POST C/documents/{id}/verified-amount` | Send `role`, `pageNumber`, positive `amountInr` with up to two decimals, optional `billNumber`. The server supplies the reviewer. |
| `GET C/review/amount-comparison` | Add `billDocumentId` and `formDocumentId` as query parameters. |
| `POST C/review/amount-explanation` · `GET C/review/amount-explanation/stream` | Same two query parameters. Choose plain text or SSE. |
| `POST C/review/policy-answer` | Send a `question` string. The claim determines the edition. |
| `POST C/review/request-documents` | Send `reason`. Include `reviewerId` in the synthetic demo. Returns 204 on success. |
| `POST C/review/final-decision` | Include `decision` as `APPROVE` or `REJECT`, plus `reason`. Include `reviewerId` in the synthetic demo. |
| `GET C/review/history` | Read reviewer actions. |
| `GET P/pages/{n}` · `GET P/pages/{n}/chunks` · `POST P/pages/{n}/index` | Inspect or index one page. |
| `POST P/search` · `POST P/answer` | Send a `question` string for edition-level retrieval or QA. |
| `PUT /api/review-batches/{uuid}` · `GET /api/review-batches/{uuid}` | Submit an array of objects with `claimReference`, `billDocumentId` and `formDocumentId`. Expect 202 on submission. Poll with GET. |

## Testing and evaluation

Run the Node checks from the repository root using Node 24. Live checks can create database records and consume provider quota. Use a disposable development database and synthetic files. Set `POLICYLENS_BASE_URL` for the backend under test and `POLICYLENS_EVAL_POLICY_ID` to the seeded ID where needed.

| Scope | Command | Requirements |
| --- | --- | --- |
| Evaluation logic | `node --test dev/eval/evidence.test.mjs dev/eval/policy-rubric.test.mjs` | Offline fixtures and a local mock server |
| Frontend | `npm run lint` and `npm run build` in `frontend/` | Run `npm ci` first |
| Backend | `sh mvnw test` or `.\mvnw.cmd test` | JDK 21, development DB and backend environment |
| MCP | `npm ci` then `npm test` in `mcp/` | Local tool tests |
| Manual correction | `node --test dev/eval/photo-review.test.mjs` | Private API and seeded policy |
| Batch | `node --test dev/eval/batch.test.mjs` | Private API and running worker |
| Scan and prompt injection | `node --test dev/eval/document-guardrail.test.mjs dev/eval/scan.test.mjs` | Private API and Gemini. The printed fixture expects SCAN-DEMO-042 and ₹24,800. |
| Policy QA | `node --test dev/eval/policy-answer.test.mjs` | Set `POLICYLENS_EVAL_CLAIM` to an indexed Optima Secure claim without an individual schedule. |
| Retrieval and citations | `node dev/eval/evidence.mjs <claim-reference>` | Replace the reference. Run two live questions first. Append `full` for all ten. No judge call is required. |
| Two-policy evidence suite | `node dev/eval/multi-policy.mjs check` | [Setup](dev/eval/README.md#two-policy-evidence-regression-suite) · [52-case benchmark](dev/eval/study1.md) |
| Evaluation dashboard | Private workspace → Evaluations → Import reports | [Judge comparison, timing and human review](dev/eval/README.md#review-reports-in-the-private-workspace) |
| Demo session isolation | `node --test dev/eval/public-demo.test.mjs` | Public demo profile and at least two visitor slots |

### What the benchmark actually measured

The [recorded baseline](dev/eval/amount-results.json) used 24 synthetic claim pairs with selectable PDF text at commit `84b0388`. Two unexpected labels, “Net payable” and “Amount claimed”, caused additional referrals.

| Measure | Observed result |
| --- | --- |
| Exact extraction of unambiguous amounts | 39 / 41 (95.1%) |
| Correct complete comparisons | 22 / 24 (91.7%) |
| Cases requiring manual review that were flagged | 6 / 6 |
| Flagged cases that required manual review | 6 / 8 |

These results cover the text parser on those fixtures. They do not estimate real handwriting accuracy, production throughput or time saved. The [evaluation guide](dev/eval/README.md) documents the 200-case synthetic bill generator, Recall@3, citation checks, refusal checks, latency percentiles and the optional Gemini judge rubric. The cursive-font set is a proxy for handwriting. Measure real penmanship separately with consented, independently labeled examples.

## Deployment and production readiness

See the [Ubuntu deployment guide](deploy/README.md) for the demo host, Nginx, certificate renewal, restart policies and health checks.

The [Dockerfile](Dockerfile) builds React, packages the static assets into the Spring Boot JAR and runs Java under a non-root user. [Demo Compose](compose.demo.yaml) publishes only the app on loopback. For a hosted demo, put HTTPS in front of port 8081, disable proxy buffering on the SSE path and run the public session checks against the hosted origin. Keep the database and vector store internal.

**Demo boundaries.** The [public filter](src/main/java/io/github/nimscreation/policylens/demo/PublicDemoFilter.java) restricts access to the browser's synthetic claim and selected routes. Demo POSTs require `X-PolicyLens-Demo: 1`. The header is a request convention, not a credential. Uploads, manual amount writes, batch submission and arbitrary indexing are unavailable in this profile. The default daily limits are 50 new cases and 100 AI-backed HTTP requests, configurable through `POLICYLENS_DEMO_DAILY_VISITORS` and `POLICYLENS_DEMO_DAILY_AI_REQUESTS`. One HTTP request may trigger several provider calls. Set provider quotas separately.

Browser sessions are local to one application instance and can expire or reset after restart. PostgreSQL usage counters, synthetic records and stored files persist in their volumes. Keep demo volumes separate from private data.

### Before handling real claims

| Area | Work still required |
| --- | --- |
| Identity and authorization | Add organization boundaries, claim assignments, account recovery, login rate limits and revocation across replicas. |
| Sensitive information | Review provider data handling, minimize documents sent externally, remove image metadata, encrypt storage and define retention and deletion procedures. |
| File processing | Enforce server-side format allowlists and content inspection across all uploads, isolate parsing, scan for malware and cap resource use. |
| Reliability | Add request limits, bounded retries, monitoring for queue age, failed scans and provider latency, and tested backup and restore procedures. |
| Scaling | Replace instance-local document storage with shared durable storage and externalize sessions before adding replicas. Rehearse index rebuilds and stale-point cleanup. |
| Decision controls | Define required evidence, escalation paths and tamper-resistant audit retention. Validate model outputs against representative cases with human reviewers. |

## Troubleshooting

| Symptom | First check |
| --- | --- |
| Vite shows a connection failure or unexpected 404 | Confirm PolicyLens is running on port 8081. Check whether another process owns that port and whether the selected profile permits the route. |
| PostgreSQL login fails | Check the Compose project, existing volume password and host port 5433. The demo database uses its own internal network. |
| Policy page returns 404 or cannot be read | Verify the ID returned by the seed query, requested page and working directory. The app resolves the policy path relative to the repository root. |
| A page opens but search returns no hits | Confirm the same policy ID was indexed in the same Qdrant instance. Check collection dimensions and the indexing response. |
| Scan or policy call fails | Verify the configured chat model, embedding access and remaining quota. Inspect backend logs without sharing keys or document contents. |
| Photo comparison returns `NEEDS_REVIEW` | Verify the role and page, save a confirmed amount for each unreadable source and compare again. |
| Explanation appears all at once | Test the SSE endpoint directly, then inspect reverse-proxy buffering and timeouts. |

## Where to start reading the code

Follow one comparison from [React](frontend/src/components/ClaimAmountComparison.jsx) through the [HTTP controller](src/main/java/io/github/nimscreation/policylens/claim/controller/ClaimAmountComparisonController.java) to the [comparison service](src/main/java/io/github/nimscreation/policylens/claim/service/ClaimAmountComparisonService.java). Then trace where each input comes from.

| Directory | Responsibility |
| --- | --- |
| [claim](src/main/java/io/github/nimscreation/policylens/claim) | Claim lifecycle, comparison, explanations and review history |
| [document](src/main/java/io/github/nimscreation/policylens/document) | Uploads, storage, extraction, scans and verified totals |
| [policy](src/main/java/io/github/nimscreation/policylens/policy) | Wording, chunking, embeddings, retrieval, ranking and answers |
| [batch](src/main/java/io/github/nimscreation/policylens/batch) | Job submission, polling and transactional processing |
| [demo](src/main/java/io/github/nimscreation/policylens/demo) | Index preparation, session-scoped claims and request limits |
| [frontend](frontend/src) | React components, API helpers and styles |
| [dev](dev) | SQL seeds, benchmarks and regression checks |
