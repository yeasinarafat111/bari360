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
- Build and run with JDK 21: JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw ...

## Package layout
```
com.southpawn.bari360
  config/        AppProperties (applink.*), security/session config
  applink/       ApplinkClient (SMS send, OTP request/verify, subscription status)
                 ApplinkCallbackController (/sms/report, /sms/receive, /subscription/notify)
                 dto/ (request/response records)
  auth/          phone + PIN sign-in (BCrypt), remember-me, session user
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
- `notifications`: userId, text, link, readFlag, createdAt (in-app bell)
- `subscriptions`: landlordId, status (from Applink), lastChargedAt, otpReferenceNo

## Applink rules (follow the installed Applink skill; it wins if anything here conflicts)
- Base URL `https://api.applink.com.bd`. Credentials go in the JSON body: `applicationId`, `password`.
- Read `statusCode` (S1000 = success), never trust HTTP 200 alone.
- Addresses use `tel:8801XXXXXXXXX`.
- **Sign-in is NOT Applink OTP.** It is phone + 6-digit PIN. SMS only reaches numbers subscribed to the app, so notifications go through `Notifier` (in-app always, SMS only to subscribed users). Subscriber ids are opaque (masked): match on them, never on the phone, and never log them unmasked. Every SMS text: ASCII, at most 100 characters.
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
`.env` and `*.pem` are in `.gitignore`. `application-prod.yml` is committed but holds no secrets: every value comes from the environment (see `deploy/bari360.env.example`).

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

## UI rules
The look is final ("clear sky"). One design system: `src/main/resources/static/css/bari360.css`. Do not restyle pages; compose them from fragments.

### CSS variables (defined once in `:root`; the only colours and fonts allowed)
| Variable | Purpose |
|---|---|
| `--sky-50` | page background, table header, muted badge fill |
| `--sky-100` | soft fills: active tab/nav, Bari Code tile, icon chips |
| `--sky-200`, `--sky-300` | focus ring, borders on highlights (tile border) |
| `--sky-500` | focus outline, hover border |
| `--sky-700` | primary: buttons, links, active nav, small highlights only |
| `--sky-800` | primary hover/active, tile label |
| `--sky-900` | headings, Bari Code digits |
| `--surface` | cards, top bar, inputs |
| `--border` | all 1px borders and dividers |
| `--text`, `--text-muted` | body text, secondary text |
| `--success-bg` / `--success` | success badge and notice |
| `--danger-bg` / `--danger` | error badge, notice and field error |
| `--info-bg` / `--info` | info badge and notice |
| `--font-heading` (Manrope), `--font-body` (Inter), `--font-code` | headings, body, Bari Code digits |
| `--radius-card` (12px), `--radius-control` (10px), `--shadow-card` | shape and the one soft card shadow |
| `--s-1` to `--s-7` | spacing scale |

### Fragments (`templates/fragments/`)
- `layout :: head('Title')`, `layout :: navbar('home|building|find|technicians|account')`, `layout :: scripts`. Sidebar pages use `<body class="b-body b-app">`.
- `bari-code :: tile(${code}, true, false)`: Bari Code tile; 2nd arg adds Copy/Share, 3rd plays the entrance once.
- `bari-code :: finder('Bari Code', ${code})`: the tile as an 8-digit search input (value may be `null`).
- `badge :: status('success', 'Building found', 'patch-check')`: variants `success`, `pending`, `danger`, `info`; icon may be `null`.
- `empty-state :: empty('door-open', 'No flats yet', 'Add your first flat below.', null, null)`: icon, title, text, optional button label and href.
- `page-header :: header('Technicians', 'Verified help.', null)`: title, subtitle, optional action fragment. `headerMeta(title, ~{::facts}, null)` when the subtitle is markup.
- `stat-card :: stat('door-open', 'Flats', ${n}, null, null)`: icon, label, value, optional unit; or pass a badge text as the last arg instead of a value.
- `form-field :: field('name', 'Building name', ~{::nameInput}, hint, error)`: label + your `<input th:fragment="nameInput" ...>` + optional hint and error text.

Use a fragment with `<th:block th:replace="~{fragments/badge :: status(...)}"></th:block>`. Do not put `th:if` on the same element as `th:replace` (replace wins); wrap it. A `'` inside a fragment argument breaks parsing; set it with `th:with` first.

### Rules
- No colour or font hard-coded in templates (no hex, no `style=`, no font names). Add a variable in `bari360.css` instead.
- Every page uses `fragments/layout.html` (head, navbar, scripts).
- Tables with 3+ columns get `class="b-table b-table--stack"` and `data-label` on cells so they stack on phones (no sideways scrolling at 375px).
- Tap targets are at least 44px high.
- One primary button (`btn-primary`) per screen; everything else is `btn-outline-primary`.
- Buttons and nav items have an icon (Bootstrap Icons) and a text label.
- Empty lists get a friendly empty state with an icon, one line and, if useful, a button.
- Error messages are short and say what to do next.
- Check every page at 375px and at desktop width before committing.
