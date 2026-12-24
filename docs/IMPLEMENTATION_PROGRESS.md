# Implementation Progress

Last updated: 2026-12-19

Status legend: ✅ done · 🟡 partial · ⬜ not started · 🚫 blocked

---

## Repository foundation

| Item | Status | Notes |
| --- | --- | --- |
| Monorepo split (`apps/web`, `server`, `apps/android`) | ✅ | npm workspaces at the root; Vite app and configs moved with history |
| Root dev/build/test scripts | ✅ | `dev`, `dev:web`, `dev:server`, `build`, `start`, `test`, `typecheck`, `db:*` |
| Shared root `.env.example` | ✅ | Browser `VITE_*` plus server variables; server loads root `.env` |
| `apps/android` Java project | ✅ | Gradle config, manifest, resources, full screen set; builds locally; device/emulator check still open |
| `packages/shared-types`, `packages/api-contract` | ⬜ | Not created |
| CI pipeline | ⬜ | No workflow files |

## Phase 1 — Repository audit ✅

- [x] Inspected web app, hooks, finance/Fuliza logic, offline layer, edge functions, migrations, Drizzle track, tests, deployment docs.
- [x] `docs/PROJECT_AUDIT.md` written from the actual repository.
- [x] `docs/ARCHITECTURE.md` written (current + target).
- [x] `docs/MIGRATION.md` written (order, mapping, verification, rollback).
- [x] `docs/IMPLEMENTATION_PROGRESS.md` (this file).
- [x] `docs/ANDROID_DESIGN_AUDIT.md` written (web mobile tokens, screen map, gap analysis).
- [ ] Remaining audit docs: `DATABASE.md`, `API.md`, `ACCOUNTING_RULES.md`, `ANDROID.md`, `NOTIFICATION_MONITORING.md`, `OFFLINE_SYNC.md`, `SECURITY.md` — to be written as their phases land.

## Phase 2 — Backend foundation ✅

| Item | Status | Evidence |
| --- | --- | --- |
| Express app + TypeScript | ✅ | `server/src/app.ts`, `server/tsconfig.json`, builds to `server/dist` |
| Health endpoint | ✅ | `GET /health` reports status, uptime and real DB state |
| Error handling | ✅ | `HttpError`, 404 and error middleware |
| Env validation | ✅ | Zod schema in `server/src/config/env.ts`; invalid config exits |
| CORS / JSON limits | ✅ | Allowlist from `CORS_ORIGIN`, 1 MB JSON cap |
| Static SPA serving | ✅ | Serves `apps/web/dist` with SPA fallback when built |
| Neon + Drizzle client | ✅ | Lazily configured; no connection required to boot |
| API versioning shell | ✅ | `/api/v1` router |
| Auth (register/login/refresh/logout/me) | ✅ | `server/src/modules/auth/*`; scrypt password hashes, HS256 access tokens, opaque rotating refresh tokens |
| Email verification (6-digit OTP) | ✅ | `server/src/modules/auth/mailer.ts` (Resend); migration `0006_email_verification.sql`; Android `VerifyEmailActivity` and `AuthActivity` flow |
| Categories API | ✅ | `GET` + `POST /api/v1/categories` (`server/src/modules/categories/*`); migration `0007_categories_and_snapshots.sql` |
| Dashboard summary API | ✅ | `GET /api/v1/dashboard/summary`; pure math + tests; includes M-Pesa/Fuliza reconciliation |
| Accounts API | ✅ | `GET`/`POST /api/v1/accounts`, `DELETE /:id`, `GET /snapshots`, `POST /reset`, `POST /:id/accrue-interest`; balances reconciled on read (M-Pesa / Fuliza rule) without changing stored rows |
| Transactions API | ✅ | `GET` with search/account/category/direction/pagination, `POST /`, `POST /batch`, `PATCH /:id`, `DELETE /:id`; duplicate M-Pesa refs rejected via `0008_mpesa_code_dedupe.sql` |
| M-Pesa SMS parser | ✅ | Deterministic parser `server/src/modules/mpesa/*`; `POST /api/v1/mpesa/parse` returns rows, warnings and errors and never writes to the database |
| SMS inbox + webhook | ✅ | `server/src/modules/smsInbox/*`; webhook key check (`x-ledger-key`), pending/approve/dismiss, key create/rotate; migration `0001` |
| Reports API | ✅ | `GET /summary` (receivables aging + `insights`) and `GET /insights` (month-over-month, savings rate); pure `insights.ts` + tests |
| Food API | ✅ | Static combos `GET /food/combos`, `POST /food/log` |
| Sessions, devices, refresh rotation | ✅ | `users`, `sessions`, `devices` tables; migration `0003_slippery_scalphunter.sql`; device upsert on register/login |
| Validation middleware | ✅ | `validateBody` (`server/src/middleware/validate.ts`) on every auth route |
| Rate limiting, security headers | ✅ | Fixed-window limiter on `/api/v1/auth`; helmet defaults (CSP off because the SPA is served from the same process) |
| Server tests | ✅ | 41 tests (`node:test` + `fetch`): auth, dashboard, accounts, transactions, reports, sms inbox, error handler; in-memory stores, no database needed |
| Auth migration applied to Neon | ✅ | `0003_slippery_scalphunter.sql` applied via `psql` (users, sessions, devices) |
| Accounts/transactions migration applied to Neon | ✅ | `0004_fearless_vargas.sql` applied via `psql` (accounts, transactions + FKs/indexes) |
| Migrations `0005`–`0008` | 🟡 | Files exist (`0005_lean_umar`, `0006_email_verification`, `0007_categories_and_snapshots`, `0008_mpesa_code_dedupe`); a dry-run on 2026-12-19 could not reach Neon (`ENETUNREACH`), so applied state is unknown |

## Phase 3 — Database and migration 🟡

- [x] Drizzle schema for the live tables (users, sessions, devices, accounts, transactions, categories, snapshots, sms inbox, keys, foods)
- [ ] Push/pull sync tables
- [x] Neon provisioned (auth, accounts, transactions, finance endpoints verified against it)
- [ ] Supabase snapshot and data copy (the `supabase/` folder is now removed from the tree)
- [x] Snapshot reset (`POST /api/v1/accounts/reset` + `account_snapshots`)
- [ ] Balance carry-over and reconciliation report
- [ ] Row-count and ownership verification
- [ ] Regression fixture on new database

## Phase 4 — Financial engine 🟡

The database functions and triggers still own balance updates. A separate double-entry ledger has not been started.

- [x] M-Pesa / Fuliza rule in one place (server `reconcileMpesaFuliza`, web `reconcileMpesaFuliza`): a negative M-Pesa balance is Fuliza debt; with no Fuliza debt M-Pesa cannot be negative
- [x] Fuliza reconciliation from SMS facts (`apps/web/src/lib/fuliza.ts`)
- [x] Net worth / M-Pesa availability calculations server-side (dashboard + accounts read path)
- [x] Snapshot reset without history loss
- [x] Interest accrual endpoint (`POST /api/v1/accounts/:id/accrue-interest`) + DB function
- [x] Row-level audit trail (`audit_log` triggers)
- [ ] Double-entry posting with balanced legs
- [ ] Idempotency keys and transaction references beyond the M-Pesa ref dedupe
- [ ] Reversal-and-replacement instead of edit/delete
- [ ] Idempotent daily accrual job

## Phase 5 — Web migration ✅ (except IndexedDB)

- [x] Typed API client (`apps/web/src/lib/api.ts`) with refresh on 401 and `VITE_API_URL`
- [x] `useFinance` / `useFood` use the Express API (Supabase calls removed)
- [x] Auth uses Express sessions (`useAuth.tsx`)
- [x] Cache persistence (React Query, localStorage) and outbox kept; flusher retries against the API
- [x] Fuliza and finance helper tests updated
- [ ] Move to IndexedDB (current cache is localStorage)

## Phase 6 — Android application 🟡

- [x] Java + XML project scaffold under `apps/android` (Gradle, manifest, theme, strings)
- [x] Design system resources: semantic light/dark palette, dimens, type appearances, card/button/field/pill styles, Material 3 theme
- [x] Navigation shell (56dp top bar, scrollable 7-item bottom nav, fragment destinations)
- [x] Launcher icon from the web logo (legacy, round, adaptive)
- [x] Bundled Inter / Space Grotesk / JetBrains Mono (instanced, Latin subset)
- [x] Reusable components: stat tiles, account card, dashboard transaction row, empty/loading/error states, `SmsCaptureCard`
- [x] Auth screens: sign in, sign up, email verification; OkHttp client, auth/finance repository layer, encrypted token store
- [x] Dashboard connected to `/api/v1/dashboard/summary`
- [x] Accounts connected to `GET`/`POST`/`DELETE /api/v1/accounts` (list, empty, error, create, delete, accrual)
- [x] Transactions connected to `GET /api/v1/transactions` (search, account, category and direction filters, pagination, loading/empty/error); each row shows its category and tapping it opens the category picker (`PATCH /api/v1/transactions/:id`)
- [x] Reports connected to `/api/v1/reports/summary` (aging + insights)
- [x] Messages / M-Pesa inbox: SMS consent, receiver, WorkManager queue, catch-up sync, `POST /api/v1/mpesa/parse`, batch confirm, approve/dismiss; SMS key UI removed; confirm disables while saving and shows toasts; on-device import reads the phone SMS database (`content://sms/inbox`) for the latest 20 M-Pesa/Fuliza transactions, grouped by transaction code, and adds them to the paste box; parse sends the user's category names and each parsed row shows its category for tapping to change before saving
- [x] Food screen (server static combos + Android)
- [ ] Settings screen (dark/light toggle, sign out, reset balances)
- [ ] Inbox badge on the Messages tab (needs a pending count from the API)
- [ ] Android SQLite persistence and general offline sync (only the SMS queue is durable)
- [ ] Device install and rendered-screen check (no emulator/system image on this machine)
- [x] APK build pipeline and download route (real debug APK at `apps/web/public/ledger.apk`, built against the production API)

## Phase 7 — M-Pesa ingestion ✅ (device check open)

- [x] Deterministic parser in `server/src/modules/mpesa` (`POST /api/v1/mpesa/parse`)
- [ ] AI assistance endpoint (suggest only)
- [x] Import review inbox endpoints (`/api/v1/sms-inbox/*`)
- [x] Webhook on Express with ledger key (`POST /api/v1/sms-inbox/webhook`, `x-ledger-key`)
- [x] Android SMS receiver, consent screen, WorkManager queue with code-based dedupe, catch-up sync
- [ ] Physical-device verification
- [x] Supabase edge functions removed

## Phase 8 — Offline synchronisation 🟡

Web offline works through the query cache and outbox. Android has a durable queue only for M-Pesa SMS delivery.

- [x] Web outbox replay against the API (`outbox.ts`, `useOutboxFlusher.ts`)
- [x] Web cache persister (localStorage)
- [x] Android SMS delivery queue + WorkManager (dedupe by M-Pesa code)
- [ ] `/api/v1/sync/push` and `/pull`
- [ ] Operation UUIDs, idempotency, conflict states
- [ ] Android SQLite cache and write queue

## Phase 9 — Deployment 🟡

- [x] Render production build fixed (compile-time deps moved to `dependencies`; commit `70bb463`)
- [x] Neon database in use
- [ ] Production env vars and migrations confirmed on Render
- [x] APK hosting at `/ledger.apk` (`apps/web/public/ledger.apk`, linked from the Apps and Landing pages)
- [ ] Health and endpoint verification on production

## Phase 10 — Final verification 🟡

- [x] Server tests (41/41) and web tests (20/20) pass
- [x] Typecheck (server + web) passes
- [x] Web build and server build re-run on 2026-12-19
- [x] Android `:app:assembleDebug` build on 2026-12-19 (local `.toolchain` JDK 21 + SDK 35); device checks still open
- [ ] Migration integrity and regression fixture
- [ ] Both clients against one backend on device
- [ ] Offline and notification tests on device
- [ ] Deployment documentation

---

## Known issues carried forward

| Issue | Status |
| --- | --- |
| Web lint reports 30 pre-existing errors (`no-explicit-any`, `require()` in Tailwind config) | Open — unchanged by the restructure |
| Drizzle schema matches the live tables, but sync tables are not designed yet | Open — Phase 8 |
| Transactions can be edited/deleted in place | Open — resolved by the Phase 4 ledger |
| Stale `bun.lockb`, `package.json.backup`, `package-lock.json.backup` at root | Open — decide whether to delete |
| Auth rate limiter is per-process memory, so limits do not hold across instances | Open — needs a shared store when the API scales beyond one process |
| `drizzle-kit generate` only resolves `drizzle-orm` after it is installed into `server/node_modules` | Open |
| APK files under `apps/web` used to belong to an unrelated app (`com.app.soldjar`, Kotlin + ads) | Resolved — `public/ledger.apk` is now the real Ledger APK (`com.financialcompass`); unused `src/assets/base.apk` removed |
| Snapshot reset zeroes balances without reverse entries | Open — resolved by Phase 4 ledger |
| `logs.txt` at repository root | Open — untracked content, decide whether to delete |

## Verification history

| Date | Check | Result |
| --- | --- | --- |
| 2026-12-05 | `npm install` (workspaces) | 662 packages, success |
| 2026-12-05 | `npm run build` (web + server) | success |
| 2026-12-05 | `npm test` (web) | 18/18 tests pass |
| 2026-12-05 | `npm run typecheck` (server + web) | pass after fixing `Auth.tsx` Zod v4 `errors` → `issues` |
| 2026-12-05 | `npm run dev` | web :8080 and API :3001 both start |
| 2026-12-05 | Server smoke test | `/health` 200, `/api/v1` 200, `/app` served SPA, unknown API route 404 JSON |
| 2026-12-05 | `npm run lint` | Fails on pre-existing errors; not introduced here |
| 2026-12-05 | Android XML well-formedness | Manifest, layout and value resources parse; Gradle build not run (no JDK/Android SDK installed) |
| 2026-12-05 | Android resource references | All `@color`/`@dimen`/`@drawable`/`@style`/`@bool`/`@font` references resolve |
| 2026-12-05 | `npm run typecheck` (server, after auth) | pass |
| 2026-12-05 | `npm test -w @mfc/server` | 7/7 auth tests pass (register, duplicate, login, rotation, replay, logout, validation, `/me`) |
| 2026-12-05 | `npm run db:generate -w @mfc/server` | generated `0003_slippery_scalphunter.sql`; not applied then |
| 2026-12-05 | `npm test -w @mfc/server` (after accounts) | 16/16 pass |
| 2026-12-05 | `gradle :app:assembleDebug` (after accounts) | success; `app/build/outputs/apk/debug/app-debug.apk` |
| 2026-12-05 | `npm test -w @mfc/server` (after transactions) | 22/22 pass |
| 2026-12-05 | `gradle :app:assembleDebug` (after transactions) | success; APK rebuilt |
| 2026-12-05 | `npm run db:migrate` (accounts/transactions) | applied `0003` + `0004` to Neon; tables and FKs created |
| 2026-12-05 | Finance endpoints against Neon | register → create investment account → backdated accrual → interest transaction → delete → empty lists, all HTTP 200/201/204 |
| 2026-12-05 | Android visual check | Not possible: no emulator binary or system image installed |
| 2026-12-19 | `npm test -w @mfc/web` | 20/20 pass (`example`, `finance`, `fuliza`) |
| 2026-12-19 | `npm test -w @mfc/server` | 41/41 pass (auth, dashboard, accounts, transactions, reports, sms inbox, error handler) |
| 2026-12-19 | `npm run typecheck` | pass (server + web) |
| 2026-12-19 | `npm run build` (web + server) | success (Vite build 4.4s; server `tsc` clean) |
| 2026-12-19 | `gradle :app:assembleDebug` | BUILD SUCCESSFUL; APK at `apps/android/app/build/outputs/apk/debug/app-debug.apk` (7.7 MB), not installed on a device |
| 2026-12-20 | `gradle :app:assembleDebug -PMFC_API_BASE_URL=https://my-financial-compass.onrender.com` | BUILD SUCCESSFUL; copied to `apps/web/public/ledger.apk`; package `com.financialcompass`; production `/health` and `/api/v1` return 200 |
| 2026-12-20 | `npm test -w @mfc/server` | 41/41 pass after adding `categoryId` filter |
| 2026-12-20 | Android category check on device | Parsed row showed category "Other"; picker listed default categories; choosing "Shopping" updated the row; Transactions screen showed the Category filter and category pills |
| 2026-12-19 | `npm run db:migrate -w @mfc/server -- --dry-run` | Could not check: Neon unreachable from this environment (`ENETUNREACH`) |
| 2026-12-22 | `gradle :app:assembleDebug -PMFC_API_BASE_URL=https://my-financial-compass.onrender.com` (native charts, version 0.2.0) | BUILD SUCCESSFUL; copied to `apps/web/public/ledger.apk` and `apps/web/public/apk/ledger-0.2.0.apk`; 0.1.0 archived at `apps/web/public/apk/ledger-0.1.0.apk`; installed on `14413155BB010472`; dashboard showed cash-flow chart and spending donut |
| 2026-12-22 | `npm run typecheck -w @mfc/web` and `npm run build -w @mfc/web` (APK version list) | Pass; `dist/ledger.apk` is 0.2.0 and `dist/apk/` has both versions |
| 2026-12-22 | `gradle :app:assembleDebug -PMFC_API_BASE_URL=https://my-financial-compass.onrender.com` (transaction CRUD, version 0.3.0) | BUILD SUCCESSFUL; copied to `apps/web/public/ledger.apk` and `apps/web/public/apk/ledger-0.3.0.apk`; installed on `14413155BB010472`; add, edit, and delete changed the balance and list. Removed Documentation tab. |
| 2026-12-22 | `gradle :app:assembleDebug -PMFC_API_BASE_URL=https://my-financial-compass.onrender.com` (sign out button, version 0.4.0) | BUILD SUCCESSFUL; copied to `apps/web/public/ledger.apk` and `apps/web/public/apk/ledger-0.4.0.apk`; installed on `14413155BB010472`; sign out returned to sign-in and the session stayed cleared after relaunch |
| 2026-12-24 | `gradle :app:assembleDebug -PMFC_API_BASE_URL=https://my-financial-compass.onrender.com` (offline saved data, version 0.5.0) | BUILD SUCCESSFUL; copied to `apps/web/public/ledger.apk` and `apps/web/public/apk/ledger-0.5.0.apk`; not installed on the phone (offline mode not tested on a device) |
