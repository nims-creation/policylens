# PolicyLens evaluation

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
