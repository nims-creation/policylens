# PolicyLens

PolicyLens is a project to help health insurance reviewers spot missing documents, check hospital bill amounts, and find the policy clause behind each finding.

## Live policy-answer regression checks

With Node 24, run `node --test dev/eval/policy-answer.test.mjs` from the repository root. Each test sends one question through the same claim-scoped endpoint as the reviewer UI. Start the API, PostgreSQL and Qdrant, configure Gemini on the backend, and index page 12 of Optima Secure version `HDFHLIP26058V082526`. Use the wording-only demo setup without an individual Policy Schedule.

The defaults are `http://localhost:8081` and demo claim `CL-aaad2984-809a-4f7b-b05b-c73d9157b692`. Set `POLICYLENS_BASE_URL` or `POLICYLENS_EVAL_CLAIM` to use another running instance or another claim linked to the same policy edition.

The first check looks for prior approval and daily signed records in the answer and a supporting citation on page 12. The second expects insufficient evidence for the patient's personal room-rent limit and an empty citation list. These are opt-in live checks with wording-based assertions; inspect the answer if a valid paraphrase fails.
