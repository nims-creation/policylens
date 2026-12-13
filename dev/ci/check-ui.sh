#!/usr/bin/env bash
set -euo pipefail
npm --prefix frontend run lint
npm --prefix frontend run build
npm --prefix mcp test
node --test dev/eval/{dashboard,evidence,judge,multi-policy,policy-isolation,policy-rubric}.test.mjs
