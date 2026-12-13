#!/usr/bin/env bash
# Disposable Linux CI runner only. The demo container already owns loopback:8081.
set -euo pipefail
bash dev/ci/check-deploy.sh
tmp=$(mktemp -d)
dc=(docker compose -p policylens-ci-host -f compose.demo.yaml -f compose.host.yaml)
export POLICYLENS_CHAT_MODEL=offline-ci-only
cleanup() {
    docker rm -f policylens-ci-edge >/dev/null 2>&1 || true
    "${dc[@]}" down --volumes
    rm -rf "$tmp"
}
trap cleanup EXIT
"${dc[@]}" config --quiet
"${dc[@]}" up -d --wait --wait-timeout 120 qdrant
if bash deploy/https.sh 'bad/host' render; then exit 1; fi
# Use the local loopback for both SNI and the certificate SAN.
bash deploy/https.sh demo.example.org render | sed 's/demo\.example\.org/127.0.0.1/g' > "$tmp/default.conf"
openssl req -x509 -nodes -newkey rsa:2048 -days 1 -subj '/CN=127.0.0.1' \
    -addext 'subjectAltName=IP:127.0.0.1' -keyout "$tmp/privkey.pem" -out "$tmp/fullchain.pem" 2>/dev/null
docker run -d --network host --name policylens-ci-edge \
    -v "$tmp/default.conf:/etc/nginx/conf.d/default.conf:ro" \
    -v "$tmp:/etc/letsencrypt/live/127.0.0.1:ro" nginx:stable-alpine
for attempt in {1..20}; do
    if curl -fsS --cacert "$tmp/fullchain.pem" https://127.0.0.1/ >/dev/null; then break; fi
    sleep 1
done
docker exec policylens-ci-edge nginx -t
[[ $(curl -sS -o /dev/null -w '%{http_code}' http://127.0.0.1/) == 308 ]]
[[ $(curl -sS -o /dev/null -w '%{http_code}' http://127.0.0.1:8081/api/auth/csrf) == 404 ]]
NODE_EXTRA_CA_CERTS="$tmp/fullchain.pem" POLICYLENS_BASE_URL=https://127.0.0.1 node --test dev/eval/public-demo.test.mjs
