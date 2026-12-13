# Publish the synthetic demo on one Linux VM

Use a dedicated Ubuntu 24.04 server with Docker Engine, Compose v2 supporting `up --wait`, systemd and a non-root deployment user with Docker access. Treat Docker access as administrator access. Verify VM, disk, IPv4, bandwidth and model costs before provisioning. This checkout does not provision cloud resources.

Nginx terminates HTTPS and forwards requests to the demo on loopback. Only TCP 80 and 443 should be public. Restrict SSH to your own IP or use an existing private access channel. Keep 8081, PostgreSQL and Qdrant closed externally. Use synthetic data only.

## 1. Prepare the host

Point a DNS A record at the server's stable public IPv4 address. The templates listen on IPv4. Remove any stale AAAA record for the demo hostname. Use a host without existing sites on ports 80 or 443.

Run these commands **on the server** after installing [Docker Engine and its Compose plugin](https://docs.docker.com/engine/install/ubuntu/).

```sh
sudo apt-get update
sudo apt-get install -y git curl nginx certbot
sudo systemctl enable --now docker nginx
docker compose version
docker info >/dev/null
git clone https://github.com/nims-creation/policylens.git
cd policylens
(umask 077 && touch .env)
chmod 600 .env
nano .env
```

Use the [demo variables](../README.md#run-the-demo). Set a new random database password, a server-side Gemini key and the working model ID in `POLICYLENS_CHAT_MODEL`. Keep the database password stable across restarts. Never include staff credentials, personal documents or private database dumps. Avoid printing resolved Compose configuration. Only the demo profile belongs on this host.

## 2. Start and verify locally

```sh
bash deploy/demo.sh init
bash deploy/demo.sh status
```

Initialization builds the image, waits for both stores and runs the one-shot page 12 indexer using Gemini quota. Expect five chunks and then `PolicyLens demo OK`. On a preparation error the script exits before starting a new app. Correct the error and rerun init. Keep all three persistent volumes.

## 3. Enable HTTPS

Replace the sample hostname. Review the scripts before running them with sudo. The first Certbot run prompts for account details and terms. Port 80 must stay reachable for renewal.

```sh
domain=demo.example.org
bash deploy/demo.sh check
sudo bash deploy/https.sh "$domain"
bash deploy/demo.sh check "$domain"
sudo certbot renew --dry-run
systemctl list-timers certbot.timer
```

The script manages only `/etc/nginx/conf.d/policylens.conf`, an ACME webroot and its renewal hook. The HTTP site serves the verification challenge and redirects other requests to the configured HTTPS hostname. On failed issuance, correct DNS or firewall settings before retrying. The HTTPS site disables proxy buffering for streaming. Keep the forwarding headers and loopback restriction together.

From another network, open the URL in two independent browser sessions. Verify distinct claim references, the ₹3,600 difference, a page 12 citation for Home Health Care and refusal to invent an approval number. Confirm the review history in one session stays private to it. These interactions consume demo quotas.

## 4. Monitor without generating claims

Run as the same deployment user from a checkout path without spaces. Lingering keeps the user's timer running after logout.

```sh
sudo loginctl enable-linger "$USER"
bash deploy/monitor.sh "$domain"
systemctl --user list-timers policylens-check.timer
journalctl --user -u policylens-check.service -n 20 --no-pager
```

The timer checks Docker health for PostgreSQL and Qdrant, the local workspace, denial of the private sign-in route and the public HTTPS page every five minutes. Failures appear in the journal. This local probe cannot report a powered-off VM or verify external reachability, actual retrieval or remaining Gemini quota. There are no external alerts. Docker restarts exited services unless manually stopped. An unhealthy but running service requires investigation.

## 5. Update or stop

Save the previous commit ID and back up the persistent data before migrations. A restart resets browser sessions. For code-only updates use the following commands.

```sh
git rev-parse HEAD
git pull --ff-only origin main
bash deploy/demo.sh update
bash deploy/demo.sh check "$domain"
```

Update skips embedding. Rerun init if replacing the policy or rebuilding the vector volume. Reapply the HTTPS or monitoring scripts after changing their templates. For a failed release inspect `bash deploy/demo.sh logs` locally. If the schema is compatible, check out the saved revision and rerun update. Otherwise restore the corresponding backups first.

To take the demo offline, disable the timer and stop the containers. This preserves volumes. A stopped application can leave Nginx returning 502. Cloud charges for provisioned resources may continue.

```sh
systemctl --user disable --now policylens-check.timer
bash deploy/demo.sh stop
```
