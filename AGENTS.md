# Bari360 — project brief for AI coding agents

Read this file first. It is the single source of truth for Claude Code and Antigravity.
Keep answers short: show code and diffs, skip long explanations.

## What we are building
Bari360: a rental-building app for Dhaka (AppQuest 2.0 hackathon, team SouthPawn).
- Landlord signs in, pins the building with phone GPS, gets an 8-digit **Bari Code**.
- Tenant signs in, finds the landlord by Bari Code / phone / email, sends a request.
- Landlord approves; both get an SMS.
- Landlord pays a plan through Applink Subscription (BDT 3/day), activated by Applink OTP.
- Rent records + rent-due SMS reminders.
- Simple verified technician directory (plumber, electrician, AC, lift, CCTV, solar).

Out of scope for now: real rent payment, utility bills, CCTV/solar sales.

## Stack
- Java 17, Spring Boot 3, Maven, package `com.southpawn.bari360`
- Spring Web, Thymeleaf + Bootstrap 5 (server-rendered, mobile-first), Spring Data JPA
- PostgreSQL in prod, H2 for local dev (`application-dev.yml`)
- Leaflet + OpenStreetMap for the map; browser `navigator.geolocation` for the GPS pin
- Port 8080. Server: Azure VM 172.197.222.180 (Ubuntu 24.04, ~0.8 GB RAM + 2 GB swap)

## Package layout
```
com.southpawn.bari360
  config/        AppProperties (applink.*), security/session config
  applink/       ApplinkClient (SMS send, OTP request/verify, subscription status)
                 ApplinkCallbackController (/sms/report, /sms/receive, /subscription/notify)
                 dto/ (request/response records)
  auth/          SMS sign-in code flow, session user
  building/      Building, Flat, BariCodeService
  tenancy/       Tenancy (REQUESTED/APPROVED/ENDED), requests + approval
  rent/          RentRecord, reminder scheduler
  technician/    Technician, Job
  web/           Thymeleaf controllers
templates/       Thymeleaf pages, one folder per module
```

## Data model
- `users`: id, phone (8801XXXXXXXXX), name, email, role (LANDLORD/TENANT/TECHNICIAN), verified, createdAt
- `buildings`: id, ownerId, name, lat, lng, bariCode (8 digits, unique), addressNote
- `flats`: id, buildingId, label, monthlyRent
- `tenancies`: id, flatId, tenantId, status, requestedAt, approvedAt
- `rent_records`: id, tenancyId, month (YYYY-MM), amount, paidOn (nullable)
- `technicians`: id, userId, trade, nidLast4, verificationStatus, rating
- `jobs`: id, requesterId, technicianId, description, status, price
- `sign_in_codes`: phone, codeHash, expiresAt, attempts
- `subscriptions`: landlordId, status (from Applink), lastChargedAt, otpReferenceNo

## Applink rules (follow the installed Applink skill; it wins if anything here conflicts)
- Base URL `https://api.applink.com.bd`. Credentials go in the JSON body: `applicationId`, `password`.
- Read `statusCode` (S1000 = success), never trust HTTP 200 alone.
- Addresses use `tel:8801XXXXXXXXX`.
- **Sign-in is NOT Applink OTP.** We generate our own 6-digit code and send it with `/sms/send`.
- Applink OTP (`/otp/request`, `/otp/verify`) is used only when a landlord starts the paid plan. Verified OTP activates the subscription.
- Before landlord-only features, check `/subscription/getSubscriberChargingInfo`. REGISTERED = allowed, TEMPORARY_BLOCKED = show top-up message.
- Never retry OTP by requesting a new one; retry verify with the same reference.
- Never log subscription notification bodies (they contain the password).
- App ID `APP_019319`. SMS short code 21213, keyword `bari360`.

## Config (environment variables, never committed)
```
APPLINK_APP_ID=APP_019319
APPLINK_PASSWORD=            # emailed by Applink after approval
APPLINK_BASE_URL=http://localhost:<mock-port>   # mock now, https://api.applink.com.bd later
DB_URL / DB_USER / DB_PASSWORD
```
`.env`, `*.pem`, `application-prod.yml` are in `.gitignore`.

## Hackathon rules to respect
- Test data only; only our whitelisted team numbers.
- Declare AI tools used (Claude Code, Antigravity, Applink skill) in README.
- Do not copy files from the Applink skill repo into this repo (licence).
- Repo must stay public / jury-accessible.

## Work split (avoid editing the same files)
| Owner | Modules |
|---|---|
| Claude Code (IntelliJ terminal) | config/, applink/, auth/, rent/ scheduler, subscription flow |
| Antigravity | web/ + templates/, building/ (incl. GPS + map page), tenancy/, technician/, seed data |

Shared files (pom.xml, entities in common use, application.yml): change only on `main`, commit right away, tell the other side.

## Git
- Branches: `cc/<task>` for Claude Code, `ag/<task>` for Antigravity. Small PRs, merge to `main` often.
- Commit after every working step. Pull before starting a task.
