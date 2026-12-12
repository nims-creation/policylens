# PolicyLens

PolicyLens is a project to help health insurance reviewers spot missing documents, check hospital bill amounts, and find the policy clause behind each finding.

## Live policy-answer regression checks

With Node 24, run `node --test dev/eval/policy-answer.test.mjs` from the repository root. Each test sends one question through the same claim-scoped endpoint as the reviewer UI. Start the API, PostgreSQL and Qdrant, configure Gemini on the backend, and index page 12 of Optima Secure version `HDFHLIP26058V082526`. Use the wording-only demo setup without an individual Policy Schedule.

The defaults are `http://localhost:8081` and demo claim `CL-aaad2984-809a-4f7b-b05b-c73d9157b692`. Set `POLICYLENS_BASE_URL` or `POLICYLENS_EVAL_CLAIM` to use another running instance or another claim linked to the same policy edition.

The first check looks for prior approval and daily signed records in the answer and a supporting citation on page 12. The second expects insufficient evidence for the patient's personal room-rent limit and an empty citation list. These are opt-in live checks with wording-based assertions; inspect the answer if a valid paraphrase fails.

## Run the recruiter demo

The public-demo profile creates one synthetic case per browser session. Open the claim, select **hospital-bill.pdf** and **claim-form.pdf**, then compare ₹24,800 billed against ₹28,400 claimed. Ask about home health care, inspect the page 12 citation, and record a human review action. The demo indexes page 12 of the supplied policy edition. An individual Policy Schedule is deliberately absent.

1. Install Docker Compose and create a local `.env` beside `compose.demo.yaml`. Set `POLICYLENS_DB_PASSWORD`, `SPRING_AI_GOOGLE_GENAI_API_KEY`, and `POLICYLENS_CHAT_MODEL` to your tested Gemini chat model supporting PDF input and streaming. The chat model and the embedding model serve different purposes.
2. Run `docker compose -f compose.demo.yaml build app`, then `docker compose -f compose.demo.yaml up -d postgres qdrant`.
3. Run `docker compose -f compose.demo.yaml run --rm prepare`. This seeds the policy, checks or creates the 3072-dimensional cosine collection, and embeds page 12 with your Gemini account. Wait for a successful exit. Retrying upserts the same point IDs.
4. Run `docker compose -f compose.demo.yaml up -d app`. Open **http://localhost:8081** and select **Open demo claim**. The production React build and the API share one origin.
5. For a public link, terminate HTTPS on your host's reverse proxy and forward to `127.0.0.1:8081`. Disable proxy buffering on the SSE route. Keep PostgreSQL and Qdrant on the internal Compose network. Run the checks below against the HTTPS origin before sharing it.

**Demo limits.** Defaults are 50 new cases and 100 AI-backed HTTP requests per database day. Set `POLICYLENS_DEMO_DAILY_VISITORS` and `POLICYLENS_DEMO_DAILY_AI_REQUESTS` before starting the app. Limits persist in PostgreSQL. A policy question may issue both embedding and chat provider calls. Set a provider-side quota separately. Browser sessions live in one app instance, expire, and reset on restart. Synthetic cases and review history persist in the demo volumes. Use dedicated demo volumes. The reviewer ID is a demo label. Public access is restricted to the session's case, the demo policy page and the fixture documents.

## Course features and verification

| Feature | How to exercise it |
| --- | --- |
| Cited RAG and reranking | A version-filtered Qdrant query retrieves up to 12 candidates. Heading and passage term coverage adjust the cosine ranking, then the best three go to the answer model. Try a home-care question and a patient-specific limit. |
| SSE | After comparing a bill and form, select **Explain comparison**. The stream emits token events and a terminal completion or failure event. |
| Multimodal structured extraction | Expand **Read scanned page with Gemini**, select a page and extract it. Only the selected PDF page is submitted. The result carries page, bill number, INR amount and missing fields. Check the source PDF before a decision. |
| MCP and tool calling | From `mcp/`, run `npm ci` and `npm test`. An MCP host can start `node server.mjs` with this working directory. For the Gemini CLI agent set `POLICYLENS_CHAT_MODEL`, `SPRING_AI_GOOGLE_GENAI_API_KEY`, and `POLICYLENS_BASE_URL` for a trusted backend; run `node assistant.mjs <claim-reference> "What is the current review status?"`. Tools read claims, compare amounts and fetch policy pages. |
| Batch | On the private API, PUT a JSON list to `/api/review-batches/{uuid}`, e.g. `[{"claimReference":"CL-…","billDocumentId":1,"formDocumentId":2}]` with actual claim and document IDs. GET the same URL for ordered outcomes. Batches accept up to 1000 items. PostgreSQL row locks coordinate workers across instances. A repeated UUID and identical input reuse the job. |
| Reviewer guardrails | Claim changes require a review endpoint. The explanation model receives numeric evidence. The seeded bill contains an instruction to approve; extracting it should leave the claim status and history unchanged. |

Run `npm run lint` and `npm run build` in `frontend/`. The backend targets JDK 21. On Windows use `.\mvnw.cmd test` with the development DB running and backend environment configured.

The Node checks use Node 24 and the project root as their working directory. Set `POLICYLENS_BASE_URL` to the instance under test.

- Public profile with at least two available visitor slots: `node --test dev/eval/public-demo.test.mjs`.
- Private API with the batch worker: `node --test dev/eval/batch.test.mjs`.
- Private API with Gemini credentials: set `POLICYLENS_EVAL_POLICY_ID` to an existing policy ID. Run `node --test dev/eval/document-guardrail.test.mjs dev/eval/scan.test.mjs`. These checks create synthetic claims. The scanned fixture has a printed ground truth of SCAN-DEMO-042 and ₹24,800.
- For the live RAG checks above, set `POLICYLENS_EVAL_CLAIM` to a claim linked to the indexed Optima Secure version. These small regression cases are not a population-level accuracy measurement.

## Evaluation results

The deterministic PDF comparison workflow extracted 39 of 41 known INR amounts exactly across 24 synthetic claim pairs. It passed 22 complete cases and flagged all six review-required cases, with two additional referrals. See the [benchmark, failure analysis and policy QA grading rubric](dev/eval/README.md).

### Handwritten bills and photos

In private mode upload a PDF, JPG or PNG (10 MB, photos up to 16 MP). Open **Read scanned page with Gemini**,
select the document role and page, then use **Extract fields**. For role-aware requests the scanner tries
PDF text first. Missing fields trigger Gemini for that page. A photo is sent as the original file, including
any embedded metadata. Use synthetic data and remove location metadata first. You can also skip extraction
and enter the values manually. The public demo disables uploads and corrections.

Check the source even if the line sum matches. NOT_CHECKED means there was no usable breakdown.
A reviewer can correct and save the amount, then rerun Compare amounts. Flyway V6 keeps previous entries.
The latest reviewer entry takes precedence for its document role. This never finalizes a claim.
Reviewer IDs are self-reported in this prototype. Keep the private API isolated.
See the [evaluation instructions](dev/eval/README.md#photo-and-handwriting-evaluation).
