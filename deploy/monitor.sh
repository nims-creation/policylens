#!/usr/bin/env bash
# Install a per-user systemd timer. Never run the checkout from a root cron job.
set -euo pipefail
cd "$(dirname "$0")/.."
[[ $EUID != 0 ]] || { echo "Use the deployment user" >&2; exit 1; }
[[ $PWD =~ ^/[a-zA-Z0-9._/-]+$ ]] || { echo 'Use a simple absolute checkout path' >&2; exit 1; }
bash deploy/https.sh "${1:-}" render >/dev/null
bash deploy/demo.sh check "$1"
units="$HOME/.config/systemd/user"
mkdir -p "$units"
cat > "$units/policylens-check.service" <<UNIT
[Unit]
Description=PolicyLens public demo health probe

[Service]
Type=oneshot
WorkingDirectory=$PWD
ExecStart=/bin/bash deploy/demo.sh check $1
TimeoutStartSec=55
UNIT
cat > "$units/policylens-check.timer" <<'UNIT'
[Unit]
Description=Check PolicyLens every five minutes

[Timer]
OnBootSec=2min
OnUnitActiveSec=5min
AccuracySec=15s

[Install]
WantedBy=timers.target
UNIT
systemctl --user daemon-reload
systemctl --user enable --now policylens-check.timer
systemctl --user start policylens-check.service
