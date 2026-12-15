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

## SMS keyword (short code 21213, keyword `bari360`)
Send these to 21213 from a registered number (replies go out as SMS):

| Message | Who | Reply |
|---|---|---|
| `bari360 code` | landlord | building name(s) and Bari Code(s) |
| `bari360 rent` | tenant | this month's rent: due or paid |
| `bari360 help` (or anything else) | anyone registered | the list of commands |

Unknown numbers get "Sign up at <app url> to use Bari360." Commands ignore case and extra spaces. To add a command, add one `SmsCommand` class in `sms/`.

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

**4. Add the secrets.** Copy `deploy/bari360.env.example` to the VM and fill it in (password from Applink, the DB password from step 3, your public `APP_URL`).
```bash
scp -i KEY deploy/bari360.env.example azureuser@172.197.222.180:/tmp/bari360.env
ssh -i KEY azureuser@172.197.222.180 'sudo install -o root -g bari360 -m 640 /tmp/bari360.env /etc/bari360/bari360.env && rm /tmp/bari360.env && sudo nano /etc/bari360/bari360.env'
```

**5. Install the service and Nginx.**
```bash
scp -i KEY deploy/bari360.service deploy/nginx-bari360.conf azureuser@172.197.222.180:/tmp/
ssh -i KEY azureuser@172.197.222.180 '
  sudo install -m 644 /tmp/bari360.service /etc/systemd/system/bari360.service
  sudo install -m 644 /tmp/nginx-bari360.conf /etc/nginx/sites-available/bari360
  sudo ln -sf /etc/nginx/sites-available/bari360 /etc/nginx/sites-enabled/bari360
  sudo rm -f /etc/nginx/sites-enabled/default
  sudo nginx -t && sudo systemctl reload nginx
  sudo systemctl daemon-reload && sudo systemctl enable bari360'
```

**6. Deploy (and every later release).** From your machine:
```bash
KEY=~/.ssh/azure.pem ./deploy/deploy.sh
```
It builds the jar, copies it over, restarts the service and checks `http://127.0.0.1:8080/actuator/health` on the VM. Logs: `sudo journalctl -u bari360 -f`.

**7. HTTPS.** Browsers only allow the GPS pin and Secure cookies on HTTPS, so get a domain pointing at the VM, then:
```bash
sudo apt install -y certbot python3-certbot-nginx
sudo certbot --nginx -d YOUR_DOMAIN
```
Set `server_name YOUR_DOMAIN;` in `/etc/nginx/sites-available/bari360` first, and `APP_URL=https://YOUR_DOMAIN` in the env file. For a plain-HTTP demo only, set `COOKIE_SECURE=false` (sign-in then works over HTTP, but the GPS pin will not).

**8. Tell Applink where you are.** In the Applink portal set the callback URLs to `https://YOUR_DOMAIN/sms/receive`, `/sms/report` and `/subscription/notify`, and make sure the VM's public IP (172.197.222.180) is on the allow-list.

**Check it works.**
```bash
curl https://YOUR_DOMAIN/actuator/health      # {"status":"UP"}
```
Then sign in with a whitelisted team number. Only `/actuator/health` is exposed; there is no H2 console and no demo data in production.

## AI tools used
- Claude Code (Anthropic)
- Google Antigravity
- Applink skill by hSenid Mobile
