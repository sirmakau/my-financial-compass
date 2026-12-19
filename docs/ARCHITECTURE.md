# Architecture — My Financial Compass

My Financial Compass runs on one Express/TypeScript API and one Neon Postgres database. The web SPA and the Android app are both thin clients of that API; neither talks to a database directly. There is no Supabase, PostgREST, RLS, or Deno edge function anywhere in the stack.

---

## 1. System overview

```text
┌────────────────────┐        ┌────────────────────┐
│  Web SPA           │        │  Android (Java)    │
│  apps/web          │        │  apps/android      │
│  Vite + React 18   │        │  XML layouts       │
└─────────┬──────────┘        └─────────┬──────────┘
          │ HTTPS  /api/v1              │ HTTPS  /api/v1
          │ Bearer access token         │ Bearer access token
          └──────────────┬──────────────┘
                         ▼
              ┌──────────────────────┐
              │  Express API         │
              │  server/             │
              │  routes → auth →     │
              │  validation →        │
              │  service → store     │
              └───────┬──────────────┘
                      │ Drizzle ORM (@neondatabase/serverless)
                      ▼
              ┌──────────────────────┐        ┌───────────────┐
              │  Neon PostgreSQL     │        │  Resend       │
              │  one database,       │        │  OTP email    │
              │  one row per user    │        │  (HTTP API)   │
              └──────────────────────┘        └───────────────┘
```

Deployment: the API runs as a Render web service; the SPA is built and served by Vercel. `VITE_API_URL` in the web build and `MFC_API_BASE_URL` in the APK build must both point at the deployed API.

---

## 2. Request paths

- **Reads/writes:** client → `/api/v1/<module>` with an access token → route → `requireAuth` → Zod validation → service → Drizzle store → Neon.
- **Authorization:** the server resolves the user from the JWT and passes `auth.userId` into every query. Ownership is enforced in the store predicates, not by database policies.
- **Balance changes:** the transaction service applies the balance delta inside the same request as the insert/update/delete, so `accounts.balance` and the transaction row cannot diverge.
- **Offline (web only):** failed writes go to a per-user outbox in `localStorage` and replay on `online`, on mount, and on a 20 s timer. Reads are served from the persisted React Query cache while offline.
- **M-Pesa import:** MacroDroid posts SMS text to `POST /api/v1/sms-inbox/webhook` with the `x-ledger-key` header; the row lands in `sms_inbox` for review. `POST /api/v1/mpesa/parse` turns raw SMS text into suggested transactions, which are only written after the user confirms.

---

## 3. Repository layout

```text
apps/web/          Vite + React SPA (pages, hooks, lib/api.ts client)
apps/android/      Java + XML client (activities, fragments, data layer)
server/            Express + Drizzle API
server/drizzle/    SQL migrations 0000–0007 + journal metadata
server/scripts/    migrate.mjs — migration runner (`npm run db:migrate`)
docs/              Architecture, audit, migration and progress notes
.env               Single root env file shared by web and server
```

---

## 4. Backend layering

```text
HTTP request → route → rate limit / requireAuth → Zod validation
            → domain service (rules, ordering)
            → store (Drizzle queries)
            → Neon PostgreSQL
```

Modules under `server/src/modules`: `auth`, `accounts`, `transactions`, `categories`, `dashboard`, `reports`, `smsInbox`, `mpesa`, `food`. Each exposes `routes.ts` and, where it owns logic or SQL, `service.ts` plus a `drizzleStore.ts`.

Shared infrastructure:

```text
config/env.ts        Zod-validated env, process exits on invalid config
db/schema.ts         Drizzle table definitions
db/client.ts         Lazily created Neon client (boot stays alive without DATABASE_URL)
middleware/          requireAuth, validate, errorHandler, asyncHandler, rateLimit
modules/auth/        service, store, drizzleStore, schemas, routes, mailer
```

### API surface (`/api/v1`)

```text
GET    /                                    service banner
POST   /auth/register                       create account → 202 verificationRequired
POST   /auth/verify-email                   confirm emailed code → tokens
POST   /auth/resend-verification            reissue code (60 s cooldown)
POST   /auth/login                          → 403 EMAIL_NOT_VERIFIED until confirmed
POST   /auth/refresh                        rotate refresh token
POST   /auth/logout                         revoke session
GET    /auth/me                             current user
GET    /accounts                            list accounts
POST   /accounts                            create account
DELETE /accounts/:id                        delete account
POST   /accounts/:id/accrue-interest        accrue interest for one account
GET    /accounts/snapshots                  opening-balance snapshots
POST   /accounts/reset                      snapshot then zero balances
GET    /transactions                        list with filters + pagination
POST   /transactions                        create (applies balance delta)
POST   /transactions/batch                  batch create
PATCH  /transactions/:id                    edit (re-applies delta)
DELETE /transactions/:id                    delete (reverses delta)
GET    /categories                          list, seeding 16 defaults on first use
POST   /categories                          create
GET    /dashboard/summary                   net worth, cash, debt, receivables
GET    /reports/summary                     period totals + insights
GET    /reports/insights                    rule-based transaction analysis
GET    /sms-inbox                           pending SMS
POST   /sms-inbox/:id/approve               convert to transaction
POST   /sms-inbox/:id/dismiss               discard
GET    /sms-inbox/key                       current webhook key
POST   /sms-inbox/key                       issue/rotate webhook key
POST   /sms-inbox/webhook                   MacroDroid ingestion (x-ledger-key)
POST   /mpesa/parse                         raw SMS → suggested transactions
GET    /food/combos                         meal combos
POST   /food/ensure-seed                    seed food catalogue
```

---

## 5. Authentication and email verification

- **Passwords:** scrypt (N=16384, r=8, p=1), stored as `scrypt$N$r$p$salt$hash`. Login pays the same hashing cost for unknown emails so timing does not reveal account existence.
- **Access tokens:** JWT, HS256, 15 min default, carrying `sub` (user id) and `sid` (session id).
- **Refresh tokens:** random, stored only as a hash (`sessions.token_hash`), 30-day default, rotated on every refresh. Reuse of a rotated token revokes the whole session family.
- **Sessions and devices:** `sessions` (with `family_id`, `user_agent`, `ip`) and `devices` (platform, label).
- **OTP signup verification:** `users.verification_code_hash` (SHA-256 of `userId:code:accessSecret`), `verification_expires_at` (15 min), `verification_attempts` (max 5), `verification_sent_at` (60 s cooldown). Codes are 6 digits and compared with `timingSafeEqual`.
- **Delivery:** `modules/auth/mailer.ts` posts to Resend's HTTP API — no SDK. Verification is enforced whenever `RESEND_API_KEY` and `RESEND_FROM_EMAIL` are set; `AUTH_REQUIRE_EMAIL_VERIFICATION` overrides that either way. Register returns `202 {verificationRequired:true}` and issues no tokens; login returns `403 {code:"EMAIL_NOT_VERIFIED"}` until the code is confirmed.

> A verified sending domain is required. Resend rejects any `from` address whose domain has not been verified with DNS records, so `RESEND_FROM_EMAIL` must use a domain you own. Until then, Resend's `onboarding@resend.dev` sandbox sender can only deliver to the Resend account owner's address.

---

## 6. Database

One Neon Postgres database, eight migrations applied through `npm run db:migrate` (`server/scripts/migrate.mjs`), which splits statements, tracks applied files in `_app_migrations`, and supports `--dry-run`. `drizzle-kit migrate` is not usable with the pinned `drizzle-orm` version.

Core tables: `users`, `sessions`, `devices`, `accounts`, `transactions`, `categories`, `account_snapshots`, `sms_inbox`, `sms_webhook_keys`, `foods`, `meal_combos`.

- **Balances:** `accounts.balance` is authoritative and mutated only by the transaction service, in the same request that changes the transaction row.
- **Fuliza:** represented by the negative M-Pesa balance, mirrored into the debt account (migration `0002`); `LEAST(0, mpesa_balance)` semantics are preserved once, server-side.
- **Snapshots:** `/accounts/reset` records opening balances in `account_snapshots` before zeroing, so history is never deleted.
- **Categories:** 16 defaults are seeded per user on first `GET /categories`.
- **IDs and money:** UUID primary keys, `NUMERIC(18,2)` for amounts.

---

## 7. Clients

### Web (`apps/web`)

- `lib/api.ts` is the single transport: base URL from `VITE_API_URL`, injects the access token, refreshes once on 401 and retries, throws `ApiError`.
- `hooks/useAuth.tsx` owns the session (signup, OTP verification, login, logout) and stores tokens in `localStorage`.
- `hooks/useFinance.ts`, `hooks/useFood.ts`, `lib/outbox.ts`, and the pages consume that API layer. Snake_case field names are mapped inside the hooks, so page code stays unchanged.
- UI: React Router 7, TanStack Query 5 with a persisted cache, Tailwind + shadcn/ui.

### Android (`apps/android`)

- Java + XML only. `data/ApiClient.java` (OkHttp) mirrors the web transport, `AuthRepository`, `FinanceRepository`, `TokenStore` (encrypted keystore) sit under it.
- Screens: `AuthActivity` (sign in / create account), `VerifyEmailActivity` (6-digit code + resend cooldown), `MainActivity` shell with `DashboardFragment`, `AccountsFragment`, `TransactionsFragment`, `MessagesFragment`, `ReportsFragment`, `FoodFragment`.
- `MpesaSmsReceiver`, `MpesaSmsService`, `MpesaSmsSync`, `MpesaNotificationListener` capture M-Pesa messages and push them to the API.
- Cleartext HTTP is permitted only for `10.0.2.2`, `localhost`, `127.0.0.1`; every other host must be HTTPS.

---

## 8. Non-functional decisions

- **Config:** validated at boot with Zod; the process exits on invalid configuration.
- **CORS:** `CORS_ORIGIN` is a comma-separated allowlist.
- **Rate limits:** login and OTP endpoints are limited per IP (`verify-email` 10/min, `resend-verification` 3/min).
- **Errors:** `{ error: { message, details } }` envelope from a single error handler.
- **Money:** `NUMERIC(18,2)`; no floating point for stored authority.
- **Tests:** `npm test -w @mfc/server` runs auth, accounts, dashboard, transactions and reports suites against the built output; the web app uses Vitest.

---

## 9. Constraints

- Preserve the web app's pages, navigation, and visual identity.
- Preserve existing financial rules and history.
- Java only for Android; no Kotlin, React Native, Capacitor, or WebView substitute.
- AI may suggest, never post. Notifications may be captured, never auto-posted.

## 10. Not yet built

- Double-entry journal (`journal_entries`, `journal_lines`); balances are still a single mutable column.
- Transaction corrections by reversal rather than in-place edit.
- Shared `packages/shared-types` and `packages/api-contract`.
- Scheduled jobs (interest accrual is invoked on demand).
- IndexedDB on web; the offline layer is `localStorage` only.
- Multi-device sync push/pull.
