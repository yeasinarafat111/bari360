#!/usr/bin/env bash
# Installed by setup-https.sh into /etc/letsencrypt/renewal-hooks/deploy/. Certbot runs it after every new or renewed certificate.
systemctl reload nginx
