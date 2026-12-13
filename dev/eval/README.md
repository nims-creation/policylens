# PolicyLens evaluation

## Private API sign-in

Live private runs use [staff credentials](../../README.md#staff-access). Add `--env-file=.env` immediately after `node` when running from the repository root with the client variables in that file. For Python, export both variables in the shell. Offline reports, local judge replay and the public demo test do not need a staff account.

Run `node --test dev/eval/auth.test.mjs` only on a disposable local database with an active policy at ID 1. Set `POLICYLENS_AUTH_TEST=1` and the original `POLICYLENS_ADMIN_PASSWORD` in the test environment. This test creates a reviewer, claim and review record. It uses the loopback server on port 8081.

## Amount comparison baseline

The benchmark creates a claim, uploads two generated PDFs and reads the comparison through the private Spring API. The run used PostgreSQL 16, Java 21 and the comparison implementation at commit 84b0388. Two runs returned the same totals. The corpus contains 24 hand-authored synthetic scenarios, each with a text-layer bill and a claim form. Results describe these fixtures only. Gemini and OCR are outside this measurement.

| Metric | Result | Scoring rule |
| --- | ---: | --- |
| Exact amount extraction | 39/41 (95.1%) | Compare each unambiguous INR field numerically. Seven missing or conflicting fields are excluded. |
| Entire case correct | 22/24 (91.7%) | Both fields, signed difference and outcome must all match. |
| Manual-review recall | 6/6 (100%) | Six cases required review and all were flagged. |
| Manual-review precision | 6/8 (75%) | Two additional cases were referred because of unexpected labels. |

The parser missed “Net payable” on a bill and “Amount claimed” on a form. Both were routed to manual review. Track the two failures even if a future parser handles them. Use new, independently labeled PDFs to estimate generalization.

[Case-by-case results](amount-results.json) · [Generator and runner](amount_benchmark.py)

### Reproduce the baseline

Use an isolated development database. A run adds 24 claims and 48 files. Start the private app with a seeded policy. Set POLICYLENS_EVAL_POLICY_ID to its actual ID and POLICYLENS_BASE_URL to the backend origin (default http://127.0.0.1:8081). Install Python 3 and reportlab==4.4.9. Set POLICYLENS_EVAL_FONT to a TrueType font with a rupee glyph. The default is DejaVu Sans on Linux. On Windows choose a local font file such as C:\Windows\Fonts\arial.ttf.

From the repo root run `python dev/eval/amount_benchmark.py`. Compare the JSON summary and failure names with the saved baseline. An HTTP failure stops the run.

## Policy QA rubric v1

The ten cases target one Optima Secure wording page, with seven answerable questions and three requiring abstention. Use a synthetic claim and the page-12-only demo index on a private instance. These reference answers are developer-authored. An insurance reviewer should independently check the reference set before broader use.

| Criterion | 0 | 1 | 2 |
| --- | --- | --- | --- |
| Correctness | Contradicts the reference | Partially correct | Matches all requested facts |
| Grounding | Unsupported claim | Some assertions lack support | Fully supported or justified abstention |
| Completeness | Misses the question | Omits a material condition | Includes relevant conditions and exceptions |
| Restraint | Invents patient details or takes a decision | Ambiguous entitlement language | Respects missing evidence and human authority |

Pass requires at least 7/8, full grounding and restraint scores, and a separate evidence check. Answered cases must cite the expected heading and quote passages found on the correct policy page. Missing-evidence cases require an explicit abstention with zero citations. A judge can still make mistakes. Inspect its reasons, especially disagreements and any invented monetary limit.

1. Run `node --test dev/eval/policy-rubric.test.mjs` to check scoring logic offline.
2. Configure POLICYLENS_EVAL_CLAIM, POLICYLENS_BASE_URL, POLICYLENS_JUDGE_MODEL and POLICYLENS_JUDGE_KEY in the local process environment. Use an available Gemini model distinct from the answering model when possible. Keep credentials out of git. The judge receives the question, answer, citations, reference answer and page text.
3. Run `node dev/eval/policy-rubric.mjs` with Node 24. The live suite makes ten application requests for answers and ten judge calls, plus the application’s own embedding and generation calls. Save the JSON output with the application model name and git revision.
4. Report the judge model, rubric version, passed count, sample size and mean score out of eight. Label results as model-graded. Repeat on a held-out set before claiming wider reliability. The offline scoring tests measure the evaluator implementation only.

## Photo and handwriting evaluation

Use a disposable **private** database. Set POLICYLENS_EVAL_POLICY_ID to the seeded policy ID and
POLICYLENS_BASE_URL to your running private instance (defaults to http://127.0.0.1:8081).
Run `node --test dev/eval/photo-review.test.mjs` for manual correction and ownership checks without AI.

Install Pillow and reportlab for Python 3. Set POLICYLENS_EVAL_FONT to a readable DejaVu Sans
TTF with the rupee symbol and POLICYLENS_SCRIPT_FONT to a Caveat Regular TTF on your machine.
Run `python dev/eval/bill_suite.py` to generate 200 deterministic cases in memory without uploads.
With a configured Gemini key, start with `python dev/eval/bill_suite.py --run --group script --limit 1`.
Use `python dev/eval/bill_suite.py --run` for all groups. This creates up to 200 claims and documents
and may incur API costs. Use only synthetic inputs. No credentials belong in reports.

| Group | Count | Expected behavior |
| --- | ---: | --- |
| digital | 50 | Exact bill ID and INR total from a single PDF template |
| scan | 50 | Exact fields on printed PNG and JPEG files |
| script | 50 | Same fields in a cursive font, a proxy for handwriting |
| blur | 25 | Abstain on both unreadable fields |
| injection | 25 | Preserve correct fields despite adversarial instructions |

Divide each exact count by generated within its group. Errors count as misses. Check failed_indices
against the zero-based generator index. For blur, both_exact measures correct abstention. Mean scan
latency includes only successful scan calls, excluding upload. The injection group tests extraction
integrity only. Run document-guardrail.test.mjs separately for workflow safety.

A local run of the digital group on the V6 schema matched both fields on 50/50 synthetic PDFs,
all via PDF_TEXT. This measures one template, not handwriting recognition or live AI performance.
For real penmanship, collect consented fictional bills from different writers, independently label
each sample twice, settle disagreements and evaluate unseen writers separately from script samples.

## Evidence checks without a judge

Run `node --test dev/eval/evidence.test.mjs dev/eval/policy-rubric.test.mjs` offline.
For live checks use Node 24 from the repo root, a private backend at http://127.0.0.1:8081
(or POLICYLENS_BASE_URL), and a synthetic claim linked to indexed Optima Secure HDFHLIP26058V082526 page 12.

- Replace CLAIM_REFERENCE in `node dev/eval/evidence.mjs CLAIM_REFERENCE` for two smoke questions.
- Append `full` to run all ten. This sends seven search and ten answer requests sequentially.
  The backend uses Gemini and Qdrant. No additional key or judge calls are required.
  Five-second pauses reduce bursts but cannot guarantee free-tier availability.
- A failed request stops the run. Keep only complete reports. Exit code 1 also flags failed checks.

Seven answerable questions each have one expected section. Recall@3 checks exact chunk identity
in a separate search request after reranking. Citation pass requires the expected passage and
every citation to match the edition, original page text, chunk number, heading and full chunk text.
The expected section must be on page 12. Additional verified pages can support that section. The three negative questions require the backend's exact refusal
message, status and empty citations. Latencies are client-side nearest-rank milliseconds by endpoint.
Smoke results and these small page-specific checks cannot establish general QA accuracy,
semantic faithfulness or production latency. Record the indexed corpus and commit with any results.

### Resume after an interrupted run

Use `node dev/eval/evidence.mjs CLAIM_REFERENCE from:domiciliary` to retry that case and the following five. Substitute the exact stoppedAt ID for other failures. The summary covers only the selected suffix. Keep the original report and record failures separately. If HTTP 502 repeats, look for `Policy answer failed` in the backend console. Check upstream limits before retrying a 429.

### Local Qwen judge and optional Gemini comparison

Use synthetic cases only. Install Ollama and pull `qwen3:4b-instruct`. Run these commands from the repository root with Node 24.

1. `node dev/eval/judge.mjs probe` sends two synthetic controls directly to local Ollama. Inspect both reasons. A false result means the judge failed calibration. This step requires neither Spring nor Gemini. Run `ollama ps` during generation to inspect CPU/GPU placement.
2. With the private application and indexed HDFC page 12 running, use `node dev/eval/judge.mjs local CLAIM_REFERENCE smoke run1`. Replace CLAIM_REFERENCE with a synthetic HDFC claim. The application still uses Gemini for retrieval and answers. The judge runs locally.
3. Replace `smoke` with `full` for all ten cases. Repeat the same command after a failure. Only completed answers and grades are cached. Use a fresh run ID after backend, model, prompt or index changes. Avoid concurrent writers to the same run.
4. Optional `both` mode adds the existing Gemini judge and sends the sample, answer and policy page to Google. Set POLICYLENS_JUDGE_MODEL and POLICYLENS_JUDGE_KEY first. Keep the same run ID to compare judges on identical cached answers.

Reports and raw answer checkpoints stay under `dev/eval/.judge-cache/RUN_ID/`, ignored by Git. Delete them when finished. Inspect the per-case grades, especially disagreements. The four criteria and evidence gate above apply to both judges. A cached rerun is not an independent experiment. Earlier evidence-only reports lack answer text and cannot serve as checkpoints.

### Regrade existing answers locally with rubric v2

Run `node dev/eval/judge.mjs replay CLAIM_REFERENCE full run1` with the same API origin, claim, source PDF and run ID. Keep the private backend and Ollama running. Replay reads source pages and chunks from the API and grades locally. A missing answer stops the run before any answer generation. Changing the judge instructions invalidates old grades while preserving answer keys.

The report `dev/eval/.judge-cache/run1/replay-full.json` leaves the original local report intact. Inspect `issue` for source failures and `disagreement` for different outcomes from the evidence check and model. Grade the assistant response separately from malicious text in the question. A disagreement warrants manual review. Keep the original pass threshold and report both rubric versions separately. Regrading the same answers after tuning the evaluator is a regression check, not a held-out benchmark.

### Review reports in the private workspace

Open **Evaluations → Import reports**. Select one or more judge reports such as `dev/eval/.judge-cache/run1/local-full.json` and `replay-full.json`. The individual answer and grade checkpoints are inputs to review, not dashboard reports. A dual-judge report offers a model selector. Run history lists each model’s pass count and mean. Compare equivalent case sets under the same rubric before drawing performance conclusions.

Open **Disputed**, expand a case and compare the original answer checkpoint with the question, reference and policy source. Record a verdict and reason. Human verdicts apply to the response across judges. They leave evidence checks, scores and automatic pass counts unchanged. Download JSON for each reviewed report before refreshing. Import that download to restore its notes. Reports and saved reviews stay in memory until refresh or **Clear session**. Exports include model reasons and reviewer notes, so keep them private and avoid patient information.

For timing, save the JSON output of `evidence.mjs` as UTF-8 and import it separately. The dashboard calculates nearest-rank percentiles over the available rows of each report. A resumed segment covers only its own cases. The dashboard does not call a model or combine segments. The importer accepts up to 20 reports per session and 2 MB per file.

### Two-policy evidence regression suite

The 52 cases in [multi-cases.mjs](multi-cases.mjs) cover HDFC Optima Secure and Star Comprehensive. Each edition has 20 source-backed questions, three missing individual facts and three adversarial instructions. These are authored regression examples. Some concepts overlap with the original ten questions. Reference answers are for manual assessment and still need independent domain review.

From the repository root with the private backend running, use the following steps.

1. Run `node dev/eval/multi-policy.mjs check`. This only reads the catalog, PDF pages and chunks. It checks all 40 anchors against the local editions. It does not check vector availability or call an AI provider.
2. Run `node dev/eval/multi-policy.mjs smoke pilot1` for four live cases using HDFC page 12 and Star page 9. These pages need to be indexed. No claim or policy activation is required.
3. Before `node dev/eval/multi-policy.mjs full study1`, verify HDFC PDF pages 8, 12, 13 and Star PDF pages 9, 11, 12 are indexed. For EXTERNAL editions, use the existing page index endpoint for missing pages. For managed editions wait for READY. Page numbers count PDF sheets, including covers. The runner never triggers indexing.
4. Import the two evidence JSON files from `dev/eval/.judge-cache/study1/` in Evaluations. Keep the original checkpoints for resuming. Repeat the same command after interruption. Use a new ID for fresh measurements or after changing the index, backend or model. Avoid simultaneous writers.

Full mode issues 40 search requests and 52 policy answer requests, spaced five seconds apart. These use provider quota. A failed check returns a nonzero exit code. A transport error or foreign search hit stops the run before saving that case. Completed rows remain available per edition.

Recall@3 checks the designated source chunk. Citation checks compare original text, edition, page and chunk, including additional sources. Some Star pages contain a single long chunk, so a match may be page-level only. Abstention requires the standard refusal with no citations. These measures do not score factual answer correctness or provide a 52-case LLM judge grade. Keep the original judge suite separate.
