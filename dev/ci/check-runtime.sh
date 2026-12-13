#!/usr/bin/env bash
# Run on a disposable runner with a migrated, seeded PostgreSQL database.
set -euo pipefail
base=http://127.0.0.1:8081
export SERVER_PORT=8081
wait_for_http() {
  for attempt in {1..60}; do
    if curl -fs --max-time 2 "$base$1" >/dev/null; then return 0; fi
    sleep 1
  done
  echo "Server did not become ready on $1" >&2
  return 1
}

case "$1" in
  private)
    export POLICYLENS_ADMIN_PASSWORD
    POLICYLENS_ADMIN_PASSWORD=$(openssl rand -hex 24)
    java -jar target/policylens-0.0.1-SNAPSHOT.jar &
    pid=$!
    trap 'kill "$pid" 2>/dev/null || true; wait "$pid" || true' EXIT
    wait_for_http /api/auth/csrf
    # Bootstrap runs after the HTTP listener starts.
    for attempt in {1..30}; do
      if [[ $(psql -Atc "SELECT count(*) FROM staff_accounts WHERE username='admin'") == 1 ]]; then break; fi
      sleep 1
    done
    POLICYLENS_AUTH_TEST=1 node --test dev/eval/auth.test.mjs
    POLICYLENS_API_USER=admin POLICYLENS_API_PASSWORD="$POLICYLENS_ADMIN_PASSWORD" node --test dev/eval/batch.test.mjs
    ;;
  demo)
    docker run -d --name demo-check --network host -e SERVER_PORT -e POLICYLENS_DB_PASSWORD \
      -e SERVER_FORWARD_HEADERS_STRATEGY=framework -e SERVER_REACTIVE_SESSION_COOKIE_SECURE=true \
      -e SPRING_AI_GOOGLE_GENAI_API_KEY -e SPRING_PROFILES_ACTIVE=public-demo \
      -e POLICYLENS_STORAGE_ROOT=/app/documents policylens-demo:local
    trap 'docker logs demo-check; docker rm -f demo-check' EXIT
    wait_for_http /
    node --test dev/eval/public-demo.test.mjs
    bash dev/ci/check-host.sh
    ;;
  *) exit 2 ;;
esac
