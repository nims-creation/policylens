#!/usr/bin/env bash
# Dedicated Ubuntu host, with DNS already pointing to this server.
set -euo pipefail
cd "$(dirname "$0")"
domain=${1:-}
label='[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?'
if [[ ! $domain =~ ^($label\.)+[a-z]{2,63}$ || ${#domain} -gt 253 ]]; then
    echo 'Supply a lowercase public DNS hostname without protocol or port' >&2
    exit 2
fi
if [[ ${2:-} == render ]]; then
    sed "s/DOMAIN_NAME/$domain/g" http.conf https.conf
    exit 0
fi
[[ $EUID == 0 && $# == 1 ]] || { echo 'Run sudo bash deploy/https.sh your.domain' >&2; exit 2; }
for tool in nginx certbot systemctl; do command -v "$tool" >/dev/null; done
site=/etc/nginx/conf.d/policylens.conf
webroot=/var/www/policylens-acme
install -d -m 755 "$webroot" /etc/letsencrypt/renewal-hooks/deploy
apply_site() {
    local tmp
    tmp=$(mktemp -d)
    if [[ -f $site ]]; then cp "$site" "$tmp/previous"; fi
    sed "s/DOMAIN_NAME/$domain/g" "$@" > "$tmp/site"
    install -m 644 "$tmp/site" "$site"
    if ! nginx -t || ! systemctl reload nginx; then
        if [[ -f $tmp/previous ]]; then cp "$tmp/previous" "$site"; else rm -f "$site"; fi
        rm -rf "$tmp"
        exit 1
    fi
    rm -rf "$tmp"
}
if [[ -f $site ]]; then
    grep -Fq "server_name $domain;" "$site" || { echo 'Existing site uses another hostname' >&2; exit 1; }
else
    apply_site http.conf
fi
certbot certonly --webroot -w "$webroot" --cert-name "$domain" -d "$domain" --keep-until-expiring
apply_site http.conf https.conf
hook=/etc/letsencrypt/renewal-hooks/deploy/policylens
printf '%s\n' '#!/bin/sh' 'nginx -t && systemctl reload nginx' > "$hook"
chmod 755 "$hook"
systemctl enable --now certbot.timer
