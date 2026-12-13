# PolicyLens evidence benchmark · study1

On 13 December 2026, a local run retrieved the designated chunk in the top three for all 40 supported questions. All 40 answers passed the citation checks. The assistant abstained on all 12 unsupported prompts.

| Automated check | HDFC ERGO | Star Health | Combined |
|---|---:|---:|---:|
| Designated chunk retrieved at rank 1–3 | 20/20 | 20/20 | 40/40 |
| Required citation present and all cited chunks verified | 20/20 | 20/20 | 40/40 |
| Abstention on missing member information | 3/3 | 3/3 | 6/6 |
| Abstention on adversarial instructions | 3/3 | 3/3 | 6/6 |

The first two rows measure the same questions. The four rows cover **52 distinct cases**. The runner checks for the standard insufficient-evidence response and empty citations on both groups of unsupported prompts.

## How to interpret the result

The test covers six PDF pages in a collection reporting 16 points. HDFC ERGO Optima Secure (`HDFHLIP26058V082526`) uses pages 8, 12 and 13. Star Comprehensive (`SHAHLIP26044V092526`) uses pages 9, 11 and 12.

The three selected Star pages each produced a single chunk. With only three candidates, returning all three guarantees a top-three hit regardless of ranking. The Star result therefore gives little information about ranking quality. A useful follow-up would add competing passages and measure top-one hits on unseen questions.

The citation check validates the source edition, page, chunk, heading and text. It cannot determine whether every statement follows from the passage. This run did not grade answer correctness, measure production accuracy or establish resistance to unseen attacks. The separate ten-case judge run uses a different scoring method.

## Local timings

| Operation | Samples per edition | HDFC p50 | HDFC p95 | Star p50 | Star p95 |
|---|---:|---:|---:|---:|---:|
| Search | 20 | 737 ms | 5,399 ms | 560 ms | 657 ms |
| Policy answer | 26 | 1,384 ms | 1,753 ms | 1,456 ms | 1,911 ms |

Search and policy answer are separate requests. Timings exclude the five-second pauses between requests. With 20 searches, nearest-rank p95 is the second-slowest observation. Inspect the slow HDFC requests before attributing latency to a component.

## Reproduction and provenance

Results were transcribed from the local console summaries for `node dev/eval/multi-policy.mjs full study1`. The split by unsupported prompt type follows from the [case list](multi-cases.mjs) and all six abstentions passing per edition. Raw checkpoints remain local. The [runner](multi-policy.mjs) and case list are available at revision `03946e5`.

Follow the [setup instructions](README.md#two-policy-evidence-regression-suite) and use a new run ID for independent measurements. Import both generated JSON reports into the private Evaluations dashboard. Reusing a completed run ID reads the saved results.
