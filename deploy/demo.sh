#!/usr/bin/env bash
# Run as the deployment user from a trusted checkout on a dedicated Linux VM.
set -euo pipefail
cd "$(dirname "$0")/.."
fail() { echo "PolicyLens: $*" >&2; exit 1; }
[[ -f .env ]] || fail "Create .env in the repository root first"
compose=(docker compose --env-file .env -f compose.demo.yaml -f compose.host.yaml)
dc() { "${compose[@]}" "$@"; }
ready() {
    local status
    curl -fsS --max-time 5 http://127.0.0.1:8081/ | grep -qi '<title>PolicyLens' || return 1
    status=$(curl -sS --max-time 5 -o /dev/null -w '%{http_code}' http://127.0.0.1:8081/api/auth/csrf) || return 1
    [[ $status == 404 ]]
}
check() {
    local service id
    for service in postgres qdrant; do
        id=$(dc ps -q "$service")
        [[ -n $id && $(docker inspect -f '{{.State.Health.Status}}' "$id") == healthy ]] || fail "$service unhealthy"
    done
    ready || fail "Public demo not ready on loopback"
    if [[ -n ${1:-} ]]; then
        curl -fsS --max-time 10 "https://$1/" | grep -qi '<title>PolicyLens' || fail "HTTPS check failed"
    fi
    echo "PolicyLens demo OK"
}
case "${1:-}" in
    init|update)
        dc config --quiet
        dc build app
        dc up -d --wait --wait-timeout 120 postgres qdrant
        if [[ $1 == init ]]; then
            dc run --rm --no-deps prepare
        fi
        dc up -d --no-deps app
        for attempt in {1..60}; do
            if ready 2>/dev/null; then check; exit 0; fi
            sleep 2
        done
        fail "Startup timed out. Run bash deploy/demo.sh logs"
        ;;
    check) check "${2:-}" ;;
    logs) dc logs --tail 80 app ;;
    status) dc ps -a ;;
    stop) dc stop app postgres qdrant ;;
    *) fail "Usage: bash deploy/demo.sh init|update|check [domain]|logs|status|stop" ;;
esac
