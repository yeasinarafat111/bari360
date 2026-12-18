# Bari360

Rental-building app for Dhaka: landlords pin their building and get a Bari Code, tenants request to join, rent records and SMS reminders, plus a verified technician directory. Built by team SouthPawn for AppQuest 2.0.

## Stack
Java 17, Spring Boot 3, Maven, Thymeleaf + Bootstrap 5, Spring Data JPA, PostgreSQL (prod) / H2 (dev), Leaflet + OpenStreetMap, Applink (SMS, OTP, Subscription).

## Run locally
```bash
cp .env.example .env     # fill in values; never commit .env
./mvnw spring-boot:run   # dev profile (H2) is the default
```
Open http://localhost:8080 . H2 console: http://localhost:8080/h2-console (JDBC URL `jdbc:h2:mem:bari360`, user `sa`).

Production uses the committed `application-prod.yml` (no secrets, everything from environment variables). See "Deploy to Azure" below.

## Credentials: dev and prod are separate
| | Dev (your laptop) | Prod (the Azure VM) |
|---|---|---|
| Applink | the local mock (`APPLINK_BASE_URL=http://127.0.0.1:8089`, password `mock-password`); no real key ever touches a laptop | the live API `https://api.applink.com.bd` and the live password from Applink |
| Where the values live | `.env` (git-ignored; copy from `.env.example`) | `/etc/bari360/bari360.env` on the server only (`chmod 600`, owner root; template: `deploy/bari360.env.example`) |
| Database | in-memory H2 | PostgreSQL |

Rules: the live Applink password is never committed, never in `.env.example`, never in chat or CI, and never on a laptop. Applink only accepts calls from the allow-listed server IP, so a laptop could not use it anyway (E1303). To rotate the password, get the new one from Applink, edit `/etc/bari360/bari360.env`, then `sudo systemctl restart bari360`. In prod the app refuses to start and names every missing setting (`APPLINK_APP_ID`, `APPLINK_PASSWORD`, `APPLINK_BASE_URL`, `DB_URL`, `DB_USER`, `DB_PASSWORD`, `APP_BASE_URL`); `APP_BASE_URL` must be the public `https://` address with no trailing slash, and it is the address used in SMS texts.

## Accounts, Applink binding and notifications
- **Sign-in is phone + 6-digit PIN** (BCrypt). Five wrong PINs lock the account for 15 minutes. "Keep me signed in" keeps a 30-day cookie (only its hash is stored). There is no SMS sign-in code: Applink only delivers SMS to numbers subscribed to the app, so a code could not reach new users.
- **Sign-up asks the role** (tenant, landlord or technician; never admin or inspector). `/login?role=technician&next=/technicians/apply` pre-selects the role and returns there; `next` is followed only for same-site paths. `/technicians/apply` needs a technician account.
- **Landlords bind to Applink once**, right after sign-up: consent box, then `/otp/request` and `/otp/verify`. The `subscriberId` Applink returns is opaque (with number masking on it looks like `tel:<base64>:operator`); it is stored exactly as given on the user and in the `subscriptions` mirror (status REGISTERED), and landlord features unlock. Login never calls Applink.
- **Tenants and technicians make no Applink call.** Their phone is shown to the landlord or customer for trust, and they get **in-app notifications** (bell in the top bar, `/notifications`).
- **Notifier:** every event goes through `Notifier`, which uses two channels: `InAppNotifier` (always) and `SmsNotifier` (only when the recipient has a REGISTERED mirror row, sent to the stored subscriberId; anyone else is skipped silently).
- **Everything Applink sends is matched on subscriberId, never on the phone:** `/sms/receive` commands, `/subscription/notify` and the reconcile job. SubscriberIds are masked in logs (`sub#a1b2c3`).
- **Optional free alerts app:** set `APPLINK_ALERTS_APP_ID` and `APPLINK_ALERTS_PASSWORD` (empty = off, the default). Tenants and technicians then see "Get free SMS alerts" on `/notifications` (consent, then the OTP of that app), and `SmsNotifier` texts them through that app.
- **SMS length:** advertisements are on, so every text in `MessageTemplates` is plain ASCII and at most 100 characters (a unit test fails otherwise).
- **Dev:** `./mvnw spring-boot:run` with the dev profile seeds demo accounts with PIN `123456` (dev only): landlord `01000000010`, tenant `01000000011`, admin `01000000091`, inspector `01000000092`. Never use this PIN anywhere else.

### Live demo data (opt-in)
`BARI360_DEMO_DATA=true` plus `BARI360_DEMO_PIN=<6 digits>` (no default) seeds a demo world once (idempotent): 3 landlords with buildings in Mirpur, Dhanmondi and Uttara, 6 tenants, 3 months of rent, 10 technicians (2 pending) and jobs in every state with a held, a disputed and a released payment. Every row has `demo=true` and shows a "Demo" badge. Phones are fake (8801000000001 to 8801000000099) and never subscribed, so no SMS is ever sent to them. Only two accounts can sign in, with the demo PIN: Demo Landlord `8801000000001` and Demo Technician `8801000000002`; `/login` shows a "Try the demo" box. Without the variable nothing is seeded.

## SMS keyword (short code 21213, keyword `bari360`)
Send these to 21213 from a registered number (replies go out as SMS):

| Message | Who | Reply |
|---|---|---|
| `bari360 code` | landlord | building name(s) and Bari Code(s) |
| `bari360 rent` | tenant | this month's rent: due or paid |
| `bari360 stop` (or `off`) | anyone | turns off every text except replies to your own commands |
| `bari360 start` | anyone | turns texts back on |
| `bari360 unsub` | anyone; landlords also lose the plan | texts off, and a landlord's plan is unsubscribed through Applink (action 0) with an SMS confirmation |
| `bari360 help` (or anything else) | anyone registered | the list of commands |

Unknown numbers get "Sign up at <APP_BASE_URL> to use Bari360." (except for stop, off, start and unsub, which work for every number). Commands ignore case and extra spaces. To add a command, add one `SmsCommand` class in `sms/`.

## Opt-out, plan cancellation and legal pages
- **Texts:** `bari360 stop` stores an opt-out for that number (table `sms_opt_outs`). `SmsSender` drops every notification to an opted-out number; replies to the person's own command (including the stop and start answers) are always sent (`SmsKind.REPLY`). Opt-outs and every command are keyed by the Applink subscriberId, not the phone.
- **Plan:** landlords can stop the plan with the *Stop plan* button on `/plan` (a confirmation page comes first) or with `bari360 unsub`. Both call Applink Subscription with action `0`, go by the returned `subscriptionStatus`, update the local mirror and confirm by SMS. Starting again needs the consent tick again.
- **Pages:** `/terms`, `/privacy` (what is stored, why, how to delete) and `/support` are public and linked from every footer and from the plan consent box. Set `SUPPORT_PHONE` and `SUPPORT_EMAIL` in `/etc/bari360/bari360.env` so `/support` shows them.
- **Callbacks** are acknowledged with S1000 first and processed afterwards on a small bounded thread pool (2 to 4 threads, 200 queued); repeats are dropped by the dedupe table.

## Service payments, disputes and payouts
- **Flow:** the technician accepts a job and quotes a price, which creates a payment (`AWAITING_PAYMENT`). The customer pays Bari360 by bank transfer or bKash and sends the transaction reference; an admin checks it and confirms (`PAID_HELD`, both sides get an SMS). When the customer closes the job (`CLOSED`) the money is held for 3 days. Approved extra work is a second payment. An hourly job (`HoldReleaseScheduler`) moves held payments past their date, with no open dispute, to `RELEASE_DUE`; the admin pays the technician (minus commission) from `/admin/payouts` and enters the transfer reference (`RELEASED`).
- **Disputes:** within 3 days of closing the customer can open a dispute with a reason and photos. Admin assigns an inspector (`/admin/disputes`), who fills the per-trade checklist at `/inspector`. Technician right: `RELEASE_DUE`. Technician wrong: `REFUNDED` (admin records the transfer) or `REDO_ORDERED` (a free redo job for another verified technician; the money is released to them when the redo job is closed). The original technician loses the dispute (a strike in the trust score through `Job.disputeLost`) and gets a mandatory training record.
- **Audit:** every state change goes through `PaymentLedger` and is written to `payment_events` (who, when, from, to, note). Money is `BigDecimal`.
- **Gateway:** `PaymentGateway` (initiate, verify) has one implementation, `ManualPaymentGateway`. An online gateway can be added later as a second implementation; the job page already shows a disabled "coming soon" option.
- **Staff:** `BARI360_ADMIN_PHONES` (plus `ADMIN_PHONE`) and `BARI360_INSPECTOR_PHONES` are provisioned at startup with the 6-digit PIN `BARI360_STAFF_PIN`; they cannot sign up through the form. Technicians add their payout details at `/technician/profile`; the number is masked everywhere except for admin.
- **Config:** see `deploy/bari360.env.example` (`BARI360_PAY_BANK_*`, `BARI360_PAY_BKASH`, `BARI360_UPLOAD_DIR` (photos, shared with technician documents), commission per trade). On an existing PostgreSQL database `SchemaUpgrade` drops the old enum CHECK constraints (users role, jobs status, technician verification status, evidence kind) at startup so the new values are accepted.

## Deploy to Azure
Target: Ubuntu 24.04 VM (about 0.8 GB RAM + 2 GB swap). The app runs as a systemd service behind Nginx, with PostgreSQL on the same VM. Files are in `deploy/`.

**1. Open the ports.** In the Azure portal, add inbound rules for ports 80 and 443 (and 22 for SSH).

**2. Install the packages on the VM.**
```bash
ssh -i KEY azureuser@172.197.222.180
sudo apt update && sudo apt install -y openjdk-21-jre-headless postgresql nginx
```

**3. Create the database and the app user.**
```bash
sudo -u postgres psql -c "CREATE USER bari360 WITH PASSWORD 'CHOOSE_A_PASSWORD';"
sudo -u postgres psql -c "CREATE DATABASE bari360 OWNER bari360;"
sudo useradd --system --home /opt/bari360 --shell /usr/sbin/nologin bari360
sudo mkdir -p /opt/bari360 /etc/bari360 && sudo chown bari360:bari360 /opt/bari360
```

**4. Add the secrets.** Copy `deploy/bari360.env.example` to the VM and fill it in (the live password from Applink, the DB password from step 3, and `APP_BASE_URL=https://172.197.222.180`).
```bash
scp -i KEY deploy/bari360.env.example azureuser@172.197.222.180:/tmp/bari360.env
ssh -i KEY azureuser@172.197.222.180 'sudo install -o root -g bari360 -m 640 /tmp/bari360.env /etc/bari360/bari360.env && rm /tmp/bari360.env && sudo nano /etc/bari360/bari360.env'
```

**5. Install the service.** (Nginx and HTTPS come in step 7.)
```bash
scp -i KEY deploy/bari360.service azureuser@172.197.222.180:/tmp/
ssh -i KEY azureuser@172.197.222.180 '
  sudo install -m 644 /tmp/bari360.service /etc/systemd/system/bari360.service
  sudo systemctl daemon-reload && sudo systemctl enable bari360'
```

**6. Deploy (and every later release).** From your machine:
```bash
KEY=~/.ssh/azure.pem ./deploy/deploy.sh
```
It builds the jar, copies it over, restarts the service and checks `http://127.0.0.1:8080/actuator/health` on the VM (the app listens on port 8080 only; Nginx is the public door). Logs: `sudo journalctl -u bari360 -f`.

**7. HTTPS on the bare IP (no domain needed).** Browsers only allow the GPS pin and Secure cookies on HTTPS, and Applink callbacks must be HTTPS. Let's Encrypt can issue a certificate for an IP address; it lives only about 6 days (the `shortlived` profile), so it renews automatically twice a day.

1. In the Azure portal, ports 80 and 443 must be open to the internet (Let's Encrypt checks on port 80).
2. Copy the `deploy/` folder to the VM and run the script as root. It installs certbot from snap (needs 5.4 or newer), then asks for the certificate with
   `certbot certonly --webroot -w /var/www/certbot --preferred-profile shortlived --ip-address 172.197.222.180`.
   ```bash
   scp -i KEY -r deploy azureuser@172.197.222.180:/tmp/deploy
   ssh -i KEY azureuser@172.197.222.180
   cd /tmp/deploy && sudo ./setup-https.sh staging   # rehearsal against Let's Encrypt staging; changes nothing permanent
   sudo ./setup-https.sh live                        # the real certificate; switches Nginx to HTTPS
   ```
   Add `CERTBOT_EMAIL=you@example.com` (with `sudo -E`) if you want expiry emails.
3. What `live` sets up: Nginx on port 80 serves `/.well-known/acme-challenge/` from `/var/www/certbot` and redirects everything else to `https://172.197.222.180`; port 443 uses `/etc/letsencrypt/live/172.197.222.180/fullchain.pem` and `privkey.pem`; a deploy hook reloads Nginx after every issue or renewal; and the systemd timer `certbot-renew.timer` runs `certbot renew` at 00:00 and 12:00.
4. Check:
   ```bash
   curl -fsS https://172.197.222.180/actuator/health        # {"status":"UP"}
   systemctl list-timers certbot-renew.timer                # next run in under 12 hours
   sudo certbot certificates                                # expiry about 6 days ahead
   ```
   Keep `COOKIE_SECURE=true`. If the certificate ever lapses, run `sudo certbot renew --force-renewal`. A domain later: change `server_name`, the certificate paths and `APP_BASE_URL`.

**8. Tell Applink where you are.** In the Applink portal, make sure the VM's public IP (172.197.222.180) is on the allow-list, then set the three callback URLs to:
- SMS delivery report: `https://172.197.222.180/sms/report`
- SMS receive (MO): `https://172.197.222.180/sms/receive`
- Subscription notification: `https://172.197.222.180/subscription/notify`

**TODO: restrict the callback paths to Applink's source IPs** (in Nginx with `allow`/`deny`, or in the Azure network rules). Ask support@applink.com.bd for Applink's source IP ranges. Until then the callbacks rely on the `applicationId`/password check and on being idempotent.

All three always answer `{"statusCode":"S1000","statusDetail":"Success"}`, ignore repeated deliveries (kept 7 days), and silently drop bad or malformed bodies.

**Check it works.**
```bash
curl https://172.197.222.180/actuator/health      # {"status":"UP"}
```
Then create an account (landlords confirm their number once with the Applink code). Only `/actuator/health` is exposed; there is no H2 console and no demo data in production.

## AI tools used
- Claude Code (Anthropic)
- Google Antigravity
- Applink skill by hSenid Mobile
