#!/usr/bin/env bash
# Get a Let's Encrypt certificate for the server's public IP address and switch Nginx to HTTPS.
# Run ON THE SERVER, as root, from a copy of this deploy/ folder:
#   sudo ./setup-https.sh staging     # test run against Let's Encrypt staging (certificate is not trusted)
#   sudo ./setup-https.sh live        # the real certificate, then HTTPS goes live
# Optional: CERTBOT_EMAIL=you@example.com sudo -E ./setup-https.sh live   (expiry notices; none by default)
# Needs: port 80 and 443 open in the Azure network rules, Nginx installed, certbot >= 5.4 (installed here by snap).
set -euo pipefail

IP="${SERVER_IP:-172.197.222.180}"
MODE="${1:-}"
HERE="$(cd "$(dirname "$0")" && pwd)"
WEBROOT=/var/www/certbot
MIN_CERTBOT=5.4

[ "$MODE" = staging ] || [ "$MODE" = live ] || { echo "Usage: sudo $0 staging|live" >&2; exit 2; }
[ "$(id -u)" -eq 0 ] || { echo "Run as root (sudo)." >&2; exit 2; }

echo "==> certbot via snap (the apt package is too old for IP certificates)"
command -v snap >/dev/null || apt-get install -y snapd
apt-get remove -y certbot python3-certbot-nginx >/dev/null 2>&1 || true
snap list certbot >/dev/null 2>&1 || snap install --classic certbot
snap refresh certbot >/dev/null 2>&1 || true
ln -sf /snap/bin/certbot /usr/local/bin/certbot
VERSION="$(certbot --version 2>&1 | awk '{print $2}')"
if [ "$(printf '%s\n%s\n' "$MIN_CERTBOT" "$VERSION" | sort -V | head -n1)" != "$MIN_CERTBOT" ]; then
  echo "certbot $VERSION is older than $MIN_CERTBOT; run: sudo snap refresh certbot --channel=latest/stable" >&2
  exit 1
fi

echo "==> Nginx on port 80 for the challenge"
mkdir -p "$WEBROOT"
if [ ! -f "/etc/letsencrypt/live/$IP/fullchain.pem" ]; then
  # Bootstrap config: port 80 only, because the full config needs the certificate files to exist.
  cat > /etc/nginx/sites-available/bari360 <<NGINX
server {
    listen 80;
    listen [::]:80;
    server_name $IP;
    location /.well-known/acme-challenge/ { root $WEBROOT; default_type text/plain; }
    location / { proxy_pass http://127.0.0.1:8080; proxy_set_header Host \$host; proxy_set_header X-Forwarded-Proto \$scheme; }
}
NGINX
  ln -sf /etc/nginx/sites-available/bari360 /etc/nginx/sites-enabled/bari360
  rm -f /etc/nginx/sites-enabled/default
  nginx -t && systemctl reload nginx
fi

echo "==> deploy hook: reload Nginx after every issue or renewal"
mkdir -p /etc/letsencrypt/renewal-hooks/deploy
install -m 755 "$HERE/certbot-deploy-hook.sh" /etc/letsencrypt/renewal-hooks/deploy/reload-nginx.sh

EMAIL_ARGS=(--register-unsafely-without-email)
[ -n "${CERTBOT_EMAIL:-}" ] && EMAIL_ARGS=(-m "$CERTBOT_EMAIL")

if [ "$MODE" = staging ]; then
  echo "==> staging test (nothing is installed; the test certificate is deleted afterwards)"
  certbot certonly --webroot -w "$WEBROOT" --preferred-profile shortlived --ip-address "$IP" \
    --staging --cert-name "$IP-staging" --non-interactive --agree-tos "${EMAIL_ARGS[@]}"
  certbot delete --cert-name "$IP-staging" --non-interactive
  echo "Staging worked. Now run: sudo $0 live"
  exit 0
fi

echo "==> real certificate"
certbot certonly --webroot -w "$WEBROOT" --preferred-profile shortlived --ip-address "$IP" \
  --cert-name "$IP" --non-interactive --agree-tos "${EMAIL_ARGS[@]}"

echo "==> full HTTPS Nginx config"
install -m 644 "$HERE/nginx-bari360.conf" /etc/nginx/sites-available/bari360
nginx -t && systemctl reload nginx

echo "==> renewal twice a day (the certificate lives about 6 days)"
install -m 644 "$HERE/certbot-renew.service" /etc/systemd/system/certbot-renew.service
install -m 644 "$HERE/certbot-renew.timer" /etc/systemd/system/certbot-renew.timer
systemctl disable --now snap.certbot.renew.timer >/dev/null 2>&1 || true   # ours replaces the snap's
systemctl daemon-reload
systemctl enable --now certbot-renew.timer

echo "Done. Check:  curl -fsS https://$IP/actuator/health   and   systemctl list-timers certbot-renew.timer"
