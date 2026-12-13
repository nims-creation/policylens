#!/usr/bin/env bash
# Test orchestration without real credentials, quota use or changes to host units.
set -euo pipefail
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cp -r deploy "$tmp"
cd "$tmp"
touch .env
export PATH="$tmp:$PATH" HOME="$tmp"
cat > docker <<'STUB'
#!/bin/bash
echo "$*" >> commands
case "$*" in
  *prepare) exit "${FAIL_PREP:-0}" ;;
  *"ps -q"*) echo container ;;
  inspect*) echo healthy ;;
esac
STUB
cat > curl <<'STUB'
#!/bin/bash
case "$*" in
  *csrf*) echo "${RESULT:-404}";;
  *) echo '<title>PolicyLens demo</title>';;
esac
STUB
cp /bin/true systemctl
chmod +x docker curl
bash deploy/demo.sh init
bash deploy/demo.sh update
test "$(grep -c prepare commands)" -eq 1
: >commands
if FAIL_PREP=1 bash deploy/demo.sh init; then exit 1; fi
if grep -q "no-deps app" commands; then exit 1; fi
if RESULT=200 bash deploy/demo.sh check 2>"$tmp/denial"; then exit 1; fi
grep -q "Public demo not ready" "$tmp/denial"
bash deploy/monitor.sh demo.example.org
if command -v systemd-analyze >/dev/null; then
    systemd-analyze verify .config/systemd/user/policylens-check.{service,timer}
fi
echo 'Deployment checks passed'
