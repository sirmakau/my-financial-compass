# Project Audit — My Financial Compass

Audit date: 2026-12-11
Scope: the `main` working tree — `apps/web`, `apps/android` and `server` on a Neon-only stack.

This document describes what exists today. It does not describe future design; see `ARCHITECTURE.md` for the system shape.

---

## 1. Repository inventory

| Area | Location | State |
| --- | --- | --- |
| Web app | `apps/web` | Vite + React 18 + TypeScript SPA, 12 route pages, API-backed, no Supabase client |
| Express API | `server` | Express 5 + TypeScript. Nine modules, 32 endpoints under `/api/v1`, JWT auth with rotating refresh tokens, Resend OTP verification |
| Database | Neon Postgres via `server/drizzle` | 8 migrations (`0000`–`0007`), applied with `server/scripts/migrate.mjs`; tracked in `_app_migrations` |
| Android app | `apps/android` | Java + XML client: auth, OTP screen, dashboard, accounts, transactions, messages, reports, food; M-Pesa SMS/notification capture |
| Tests | `server/src/**/*.test.ts`, `apps/web/src/**/*.test.ts` | 5 server suites (25 tests) run on the built output; 3 web Vitest files (13 tests) |
| Deployment | Render (API), Vercel (SPA) | Configured through env vars only; no CI workflow |
| Docs | `docs/` | `ARCHITECTURE.md`, `PROJECT_AUDIT.md`, `MIGRATION.md`, `IMPLEMENTATION_PROGRESS.md`, `ANDROID_DESIGN_AUDIT.md` |

Toolchain: Node 20+, npm workspaces (`apps/web`, `server`). Vite 8, React 18, TypeScript 5.8, Tailwind 3, shadcn/ui, TanStack Query 5, React Router 7, Vitest; Express 5, Drizzle ORM, `@neondatabase/serverless`, Zod.

Supabase is gone: `supabase/` and `@supabase/supabase-js` were removed, and neither client calls PostgREST, RPCs, or edge functions. `docs/MIGRATION.md` still describes the historical migration and is retained as background.

---

## 2. What the clients do

### Web routes

Public: `/`, `/apps`, `/Documentation`, `/auth`, `/terms`.
Authenticated: `/app`, `/accounts`, `/transactions`, `/import`, `/inbox` (redirects to `/import`), `/reports`, `/food`, `/Documentation` inside the app shell. `ProtectedRoute` redirects unauthenticated visitors to `/auth`.

### Data access

Every read and write goes through `apps/web/src/lib/api.ts`:

| Operation | Endpoint |
| --- | --- |
| Signup, OTP verify, login, refresh, logout, me | `/auth/*` |
| Accounts list/create/delete | `/accounts` |
| Interest accrual | `POST /accounts/:id/accrue-interest` |
| Categories list/create (16 defaults seeded) | `/categories` |
| Transactions list/create/batch/edit/delete | `/transactions` |
| Balance reset and snapshots | `POST /accounts/reset`, `GET /accounts/snapshots` |
| SMS inbox list/approve/dismiss, webhook key | `/sms-inbox/*` |
| Reports summary and insights | `/reports/summary`, `/reports/insights` |
| Food combos and seed | `/food/*` |

The transport injects the access token, refreshes once on a 401 and retries, and raises `ApiError` with the server's `{ error: { message, details } }` body.

### Offline behaviour (web)

- React Query cache persisted to `localStorage` (`finance-cache-v1`, 7-day retention).
- Failed writes queue in a per-user outbox (`finance-outbox-v1:<userId>`), max 8 attempts, replayed on mount, on `online`, and every 20 s.
- `useBackendStatus` polls the API and drives `BackendStatusPill`.
- No IndexedDB.

### Android

`AuthActivity` handles sign in and create account; a `403 EMAIL_NOT_VERIFIED` response or a `202 verificationRequired` response routes to `VerifyEmailActivity`, which takes the 6-digit code, shows a resend countdown, and opens `MainActivity` on success. `TokenStore` keeps tokens in the Android keystore; `ApiClient` performs the refresh-on-401 dance. `MpesaSmsReceiver` / `MpesaSmsService` / `MpesaNotificationListener` capture M-Pesa messages for the inbox.

---

## 3. What works

- Email/password auth with scrypt hashes, 15-minute JWT access tokens, hashed rotating refresh tokens, session families, device records, and per-IP rate limits.
- Signup email verification: 6-digit code, SHA-256 + secret pepper, 15-minute TTL, 5 attempts, 60-second resend cooldown, delivered through Resend's HTTP API.
- Account, transaction and category CRUD, with balance deltas applied in the same request as the transaction write.
- Transaction editing and deletion with the balance delta reversed correctly.
- Category defaults (16) seeded on first listing; snapshots written before a balance reset.
- Dashboard summary and reports summary/insights computed server-side; insights are deterministic rule-based analysis of the user's transactions (no LLM).
- M-Pesa import: raw SMS parsing endpoint plus a keyed MacroDroid webhook into `sms_inbox` with approve/dismiss.
- Offline cache, outbox replay, and backend status pill on web.
- Fuliza classification shared through `lib/fuliza.ts` with regression fixtures; net-worth/debt/M-Pesa calculations in `lib/finance.ts`.
- Web typecheck and build pass; API `tsc` passes; 25 server tests and 13 web tests pass.
- The Android debug APK builds offline and runs on a physical device against the API.

---

## 4. Gaps

| Gap | Impact |
| --- | --- |
| `accounts.balance` is a single mutable column | No double-entry journal; no immutable posting trail |
| Transactions can be edited/deleted in place | History is rewritable rather than reversed |
| Interest accrual is on-demand | No scheduled job runs it daily |
| No sync push/pull API | Multi-device offline sync is not implemented |
| No IndexedDB on web | Offline reads rely on `localStorage` |
| No `packages/shared-types` / `api-contract` | Web, server and Android types drift independently |
| No CI workflow | Builds and tests are manual |
| No APK distribution pipeline | The APK is a local build output |
| Neon reachability from some networks | `fetch failed` / connection timeouts produce intermittent 500s; the app reports them as request failures |

---

## 5. Inconsistencies

- `docs/MIGRATION.md` and `docs/IMPLEMENTATION_PROGRESS.md` still reference Supabase paths and phases that no longer exist in the tree.
- Two APK copies remain in the web assets (`apps/web/public/ledger.apk`, `apps/web/src/assets/base.apk`) alongside the real Gradle build.
- `package.json.backup`, `package-lock.json.backup` and a stale root `bun.lockb` sit next to the npm workspace manifests.
- `drizzle-kit` cannot migrate this project (version mismatch with `drizzle-orm`); `server/scripts/migrate.mjs` is the supported path, with its own `_app_migrations` tracker.

---

## 6. Data model in use

`users`, `sessions`, `devices`, `accounts`, `transactions`, `categories`, `account_snapshots`, `sms_inbox`, `sms_webhook_keys`, `foods`, `meal_combos`.

Ownership boundary: every store query filters on `user_id`/`userId` derived from the verified token. There is no RLS; the API is the only door to the database.

---

## 7. Risks

1. **Neon availability.** The API is a thin layer over a remote Postgres. When the database endpoint drops requests, every authenticated screen fails; there is no response cache or retry at the store layer.
2. **No password reset.** There is no forgot-password flow; a locked-out user has no self-service route.
3. **Resend domain.** Delivery requires a verified sending domain. Without one, signup verification cannot complete for real users, and an unverified `from` domain causes the mailer to throw, which surfaces as a failed signup.
4. **Secret rotation.** `JWT_ACCESS_SECRET` is reused to pepper OTP hashes; rotating it invalidates outstanding codes (acceptable) but must be a deliberate step.
5. **Single service.** API, database and email provider are three external dependencies with no failover.

---

## 8. Conclusion

The stack is now Neon-only and self-owned: one Express API, one Postgres database, one email provider, and two clients that speak the same JSON contract. Remaining work is about accounting rigour (journal, reversals), operations (CI, scheduled jobs), and client polish — not about removing a backend provider.
