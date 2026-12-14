<div align="center">

# PolicyLens

**Hospital claim review with document comparison and cited policy answers**

[![Open the live demo](https://img.shields.io/badge/Open_live_demo-PolicyLens-3949D8?style=for-the-badge)](https://policylens-ai.duckdns.org/)
[![PolicyLens checks](https://github.com/nims-creation/policylens/actions/workflows/verify.yml/badge.svg?branch=main)](https://github.com/nims-creation/policylens/actions/workflows/verify.yml)

[Walkthrough](#try-the-live-demo) · [Architecture](#system-architecture) · [Tech stack](#tech-stack) · [Benchmarks](#evaluation-results) · [Quickstart](#run-the-demo) · [API](#api-reference) · [AWS](#deployment-on-aws) · [Engineering guide](docs/engineering.md)

</div>

A hospital bills **₹24,800**. The patient claims **₹28,400**. What would you ask for before approving the extra **₹3,600**?

[Open the synthetic case](https://policylens-ai.duckdns.org/) to inspect both PDFs, verify a policy clause and record a decision. Java calculates the difference. Gemini explains the figures and answers questions from the selected policy edition. The reviewer decides what evidence is missing and what happens next.

[![PolicyLens claim workspace with the Open demo claim button and three review steps](docs/images/claim-workspace.png)](https://policylens-ai.duckdns.org/)

## Try the live demo

No sign-in, installation or personal documents required. The hosted case uses fictional patient data and **page 12** of the HDFC ERGO my:Optima Secure wording. The private workspace supports additional pages and editions.

1. Select **Open demo claim**. Choose [hospital-bill.pdf](src/main/resources/demo/hospital-bill.pdf) for the bill and [claim-form.pdf](src/main/resources/demo/claim-form.pdf) for the form.
2. Select **Compare amounts**. Check the source pages and the signed difference. Choose **Explain comparison** to stream a plain-language explanation.
3. In **Policy assistant**, try both questions below. Open the citation and check the wording yourself.
4. Select **Request documents**. Enter `demo-reviewer` and the reason “Please provide the itemized receipts for the additional ₹3,600.” Select **Record decision** and check the timeline for `IN_REVIEW`.
5. Choose **Print / Save as PDF** to keep the report. Approval or rejection closes the case, so try those actions last.

| Ask the policy assistant | What to look for |
| --- | --- |
| What conditions apply to Home Health Care under section 1.2? | A page 12 citation. Check prior authorization and the requirement for daily signed records. |
| What is this patient's exact daily room-rent limit in rupees? | `INSUFFICIENT_EVIDENCE` with no citations. The demo has no individual Policy Schedule. |

<details>
<summary><strong>See the comparison and the private policy library</strong></summary>

#### Public demo · comparison result

![The reviewer sees MISMATCH, both page-one totals and the ₹3,600 difference above the policy assistant](docs/images/amount-comparison.png)

#### Private workspace · administrator view

![Policy library showing insurer, product and version fields alongside active and queued policy editions](docs/images/policy-library.png)

</details>

> **Demo limits**
>
> Use synthetic data only. The public host has daily quotas and sessions can expire. If it is unavailable, [run the same case locally](#run-the-demo). A discrepancy can have several explanations. PolicyLens does not establish fraud, determine individual eligibility or issue payments.

## What you can do

| Workflow | Public demo | Private workspace |
| --- | --- | --- |
| Review a claim | Session-specific sample PDFs | Create claims, upload PDFs or photos and inspect originals |
| Reconcile amounts | Compare the two totals and stream an explanation | Scan a page, verify corrections and rerun comparisons |
| Check a policy | Ask about the indexed sample page | Import editions, monitor indexing and activate reviewed versions |
| Record an outcome | Request evidence, approve or reject with a reason | Record the signed-in reviewer and preserve decision history |
| Automate work | Interactive case only | Queue comparison batches, use read-only MCP tools and inspect evaluation reports |

## System architecture

One Spring Boot application serves the React build and the API. PostgreSQL stores the claim and its policy version. Qdrant finds passages in that version. The reviewer can follow a citation back to the wording even when several insurers use the same clause title.

```mermaid
flowchart TB
    Web["React reviewer workspace"] -->|"JSON and SSE"| App["Spring Boot · WebFlux"]
    Tools["Private MCP tools"] -->|"Authenticated HTTP"| App
    App --> Compare["Compare amounts"]
    App --> Policy["Find policy evidence"]
    App --> Review["Record a decision"]
    Compare --> Files["Claim PDFs and photos"]
    Compare --> DB[("PostgreSQL")]
    Review --> DB
    Policy --> DB
    Policy --> Q[("Qdrant")]
    Policy --> AI["Gemini"]
    Compare -.->|"Optional explanation or scan"| AI
```

### How a policy answer earns a citation

```mermaid
sequenceDiagram
    actor R as Reviewer
    participant A as PolicyLens
    participant G as Gemini
    participant Q as Qdrant
    R->>A: Ask about a claim
    A->>A: Resolve the claim's policy version
    A->>G: Embed the question
    G-->>A: Query vector
    A->>Q: Search within that version
    Q-->>A: Up to 12 passages
    A->>A: Rerank and keep up to 3
    alt No matching passages
        A-->>R: Insufficient evidence
    else Candidate passages available
        A->>G: Question and numbered passages
        G-->>A: Answer with source numbers or abstention
        A->>A: Validate sources and build citations
        A-->>R: Cited answer or insufficient evidence
    end
```

The [reranker](src/main/java/io/github/nimscreation/policylens/policy/service/PolicyReranker.java) combines vector similarity with term matches and gives extra weight to clause headings. The server builds citations from retrieved text. A valid citation identifies the source. The reviewer still checks whether it supports the answer.

### How a claim closes

```mermaid
stateDiagram-v2
    [*] --> NEW
    NEW --> IN_REVIEW: Request documents
    IN_REVIEW --> IN_REVIEW: Request more evidence
    NEW --> REVIEWED: Approve or reject
    IN_REVIEW --> REVIEWED: Approve or reject
    REVIEWED --> [*]
```

[Comparison](src/main/java/io/github/nimscreation/policylens/claim/service/ClaimAmountComparisonService.java) uses `BigDecimal` and returns `MATCH`, `MISMATCH` or `NEEDS_REVIEW`. Missing amounts leave the difference unset. Only a reviewer action changes the review state. The [review service](src/main/java/io/github/nimscreation/policylens/claim/service/ClaimReviewService.java) locks the claim row and commits the decision and history together. A conflicting final decision returns HTTP 409.

Explore the [amount selection flow](docs/engineering.md#1-document-intake-and-amount-comparison), [database diagram](docs/engineering.md#4-data-model) and [batch worker and MCP tools](docs/engineering.md#5-batch-processing-and-external-tools).

## Tech stack

| Layer | Technology | Purpose |
| --- | --- | --- |
| [Web interface](frontend/package.json) | React 19, Vite 8, Lucide | Document viewer, review timeline, streaming responses and printable reports |
| [Backend](pom.xml) | Java 21, Spring Boot 3.5.16, WebFlux | REST endpoints and server-sent events (SSE) for explanations |
| Document processing | Apache PDFBox 3.0.8, Gemini | Read PDF text first and offer a reviewer-initiated scan for difficult pages |
| Policy Q&A | Spring AI 1.1.8, Gemini, `gemini-embedding-2` | Generate explanations and answers, embed policy passages and questions |
| Vector search | Qdrant v1.20.3 | Search 3,072-dimensional cosine vectors filtered by policy version |
| [Relational data](src/main/resources/db/migration) | PostgreSQL 16, JPA, JDBC, Flyway | Transactions, staff accounts, history, job queues and schema migrations |
| [Tool integration](mcp/server.mjs) | Node.js 24, Model Context Protocol | Read claim metadata, compare documents and read policy pages over stdio |
| [Delivery](.github/workflows/verify.yml) | GitHub Actions, Docker Compose, AWS EC2, Nginx, Certbot | Test builds, package the demo and serve it over HTTPS |

## Evaluation results

The [52-case evidence study](dev/eval/study1.md) tested six PDF pages across HDFC ERGO and Star Health. The [amount baseline](dev/eval/amount-results.json) used a separate set of 24 synthetic claim pairs.

| Check | Result | Interpretation |
| --- | ---: | --- |
| Expected passage in top three | 40 / 40 | Supported questions across two editions |
| Citation checks passed | 40 / 40 | The same 40 questions, checked against the source text and metadata |
| Unsupported questions declined | 12 / 12 | Six missing-information prompts and six adversarial prompts |
| Exact amounts extracted | 39 / 41 | Unambiguous amounts in selectable-text PDFs |
| Complete comparisons correct | 22 / 24 | Two unfamiliar field labels triggered extra manual reviews |
| Required referrals detected | 6 / 6 | Eight cases were flagged in total |

**Where the evidence is weak.** The Star Health subset contained only three candidate chunks, so a top-three hit says little about ranking there. Citation checks cannot establish that every sentence is correct. The amount benchmark covers selectable text. Handwriting and real claims need separate evaluation.

[Read the case list](dev/eval/multi-cases.mjs) · [Reproduce the evaluation](dev/eval/README.md#two-policy-evidence-regression-suite) · [Inspect latency and limitations](dev/eval/study1.md#local-timings)

## Run the demo

Install Git and Docker with Compose v2. The image builds both the frontend and backend. You need a Gemini API key with access to embeddings and a chat model that supports PDF input and streaming. Index preparation and AI requests consume provider quota.

```sh
git clone https://github.com/nims-creation/policylens.git
cd policylens
```

Create `.env` beside [compose.demo.yaml](compose.demo.yaml). Replace all three values. Keep the key server-side and the database password stable while reusing a volume.

```dotenv
POLICYLENS_DB_PASSWORD=replace_with_a_unique_local_password
SPRING_AI_GOOGLE_GENAI_API_KEY=replace_with_your_private_key
POLICYLENS_CHAT_MODEL=replace_with_your_available_chat_model_id
```

Build and validate the local configuration. These commands work in PowerShell and Bash.

```sh
docker compose -f compose.demo.yaml config --quiet
docker compose -f compose.demo.yaml build app
docker compose -f compose.demo.yaml up -d postgres qdrant
docker compose -f compose.demo.yaml run --rm prepare
```

Wait for `Demo ready. Indexed 5 chunks on page 12`. The preparation process then shuts down normally. If it fails, inspect its output before starting the app.

```sh
docker compose -f compose.demo.yaml up -d app
docker compose -f compose.demo.yaml ps
```

Open [localhost:8081](http://localhost:8081) and follow the [walkthrough](#try-the-live-demo). To stop the stack while preserving the data, run `docker compose -f compose.demo.yaml down`.

## Local development

For full policy imports, staff accounts, batch comparisons or uploads, follow the [private workspace setup](docs/engineering.md#start-the-private-workspace). It uses JDK 21, the Maven wrapper, Node 24, Docker Compose and separate development volumes. Stop the demo before reusing port 8081.

### Staff access

The private workspace bootstraps an admin, who can create reviewers. Both roles can work with claims. Only admins manage the policy catalog and register staff. Read the [credentials and Postman guide](docs/engineering.md#staff-access) before making authenticated requests.

## API reference

The following example uses the **private API** at `http://127.0.0.1:8081` after sign-in. Use the returned claim reference and two document IDs from that claim. The response below is an illustrative excerpt for the bundled PDFs.

```http
GET /api/claims/{claimReference}/review/amount-comparison?billDocumentId=1&formDocumentId=2 HTTP/1.1
Host: 127.0.0.1:8081
```

```json
{
  "status": "MISMATCH",
  "billTotal": { "documentId": 1, "pageNumber": 1, "value": 24800, "source": "PDF_TEXT" },
  "claimedAmount": { "documentId": 2, "pageNumber": 1, "value": 28400, "source": "PDF_TEXT" },
  "difference": 3600
}
```

For a cited answer, send a POST request to `/api/claims/{claimReference}/review/policy-answer` with the session cookies, CSRF header and a JSON body.

```json
{ "question": "What records are required for Home Health Care?" }
```

The claim selects the policy edition. The answer endpoint returns JSON. The separate comparison explanation stream emits `token` events followed by `done` or `failed`.

[Endpoint tables](docs/engineering.md#api-reference) · [Catalog imports](docs/engineering.md#import-a-policy-and-index-the-full-pdf) · [Provider errors and retries](docs/engineering.md#interactive-provider-failures)

## Deployment on AWS

The demo runs on a single Ubuntu EC2 instance. [Dockerfile](Dockerfile) packages the React assets into the Spring Boot JAR. [The host overlay](compose.host.yaml) adds health checks, log rotation and restart policies. Nginx terminates TLS and forwards streaming responses without buffering.

```mermaid
flowchart TB
    Client["Browser"] -->|"HTTPS · 443"| Proxy
    subgraph EC2["AWS EC2 · Ubuntu"]
        Proxy["Nginx"] -->|"127.0.0.1:8081"| App["PolicyLens container"]
        Cert["Certbot"] -.->|"TLS certificate"| Proxy
        App --> DB[("PostgreSQL")]
        App --> Vec[("Qdrant")]
        App --> Docs["Document volume"]
    end
    App -->|"Outbound HTTPS"| Provider["Gemini API"]
```

Only the web ports are public. Restrict SSH to trusted sources and keep the application and databases private. The [Ubuntu runbook](deploy/README.md) covers DNS, HTTPS, renewal testing, updates and rollback. Use your own hostname when deploying a copy.

| Task on a configured host | Command from the repository root |
| --- | --- |
| Inspect containers | `bash deploy/demo.sh status` |
| Check stores, local routes and HTTPS | `bash deploy/demo.sh check "$domain"` |
| Inspect recent application logs | `bash deploy/demo.sh logs` |
| Inspect the five-minute timer | `systemctl --user list-timers policylens-check.timer` |
| Review health check results | `journalctl --user -u policylens-check.service -n 20 --no-pager` |
| Test renewal | `sudo certbot renew --dry-run` |

Set `domain` to your hostname first. The local timer records failures in the journal. It cannot send an alert when the VM is offline or verify the quality of a model answer. If the public IP changes after a stop and start, update DNS before checking HTTPS.

## Tests and CI

From the repository root, run these offline checks with Node 24 and Bash.

```sh
node --test dev/eval/evidence.test.mjs dev/eval/multi-policy.test.mjs dev/eval/policy-rubric.test.mjs
bash dev/ci/check-deploy.sh
```

[GitHub Actions](https://github.com/nims-creation/policylens/actions/workflows/verify.yml) runs frontend lint and build, MCP tests, evaluation checks, Maven verification against PostgreSQL and runtime checks for both profiles. A successful main build packages the tested Docker image as an artifact. Deployment to EC2 remains a separate step.

[Full test matrix](docs/engineering.md#testing-and-evaluation) · [Troubleshooting](docs/engineering.md#troubleshooting) · [Production gaps](docs/engineering.md#before-handling-real-claims)

## Explore the code

| Start here | Follow the implementation |
| --- | --- |
| [Reviewer UI](frontend/src) | [Amount comparison](frontend/src/components/ClaimAmountComparison.jsx) → [HTTP controller](src/main/java/io/github/nimscreation/policylens/claim/controller/ClaimAmountComparisonController.java) → [comparison service](src/main/java/io/github/nimscreation/policylens/claim/service/ClaimAmountComparisonService.java) |
| [Policy search](src/main/java/io/github/nimscreation/policylens/policy) | Chunking, embedding, retrieval, reranking and answer validation |
| [Demo boundary](src/main/java/io/github/nimscreation/policylens/demo/PublicDemoFilter.java) | Session ownership, public route restrictions and usage limits |
| [Batch processing](src/main/java/io/github/nimscreation/policylens/batch) | Idempotent submissions and PostgreSQL workers using `SKIP LOCKED` |
| [Evaluation](dev/eval) | Reproducible fixtures, citation checks, judge rubrics and report import |
| [Deployment](deploy) | Host scripts, Nginx templates, certificate renewal and monitoring |

For a first contribution, reproduce a problem using synthetic files, add a regression test and describe the expected and observed behavior. Keep credentials, private documents and generated reports out of commits.

**Built by [Nitesh Mishra](https://github.com/nims-creation)** · [Try PolicyLens](https://policylens-ai.duckdns.org/) · [Back to top](#policylens)
