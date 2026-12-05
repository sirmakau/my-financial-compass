# Implementation Progress

Last updated: 2026-12-05

Status legend: ✅ done · 🟡 partial · ⬜ not started · 🚫 blocked

---

## Repository foundation

| Item | Status | Notes |
| --- | --- | --- |
| Monorepo split (`apps/web`, `server`) | ✅ | npm workspaces at the root; Vite app and configs moved with history |
| Root dev/build/test scripts | ✅ | `dev`, `dev:web`, `dev:server`, `build`, `start`, `test`, `typecheck`, `db:*` |
| Shared root `.env.example` | ✅ | Browser `VITE_*` plus server variables; server loads root `.env` |
| `apps/android` Java project | 🟡 | Gradle config, manifest, launcher activity and theme; no features, never compiled (no JDK/SDK on this machine) |
| `packages/shared-types`, `packages/api-contract` | ⬜ | Not created |
| CI pipeline | ⬜ | No workflow files |

## Phase 1 — Repository audit ✅

- [x] Inspected web app, hooks, finance/Fuliza logic, offline layer, edge functions, migrations, Drizzle track, tests, deployment docs.
- [x] `docs/PROJECT_AUDIT.md` written from the actual repository.
- [x] `docs/ARCHITECTURE.md` written (current + target).
- [x] `docs/MIGRATION.md` written (order, mapping, verification, rollback).
- [x] `docs/IMPLEMENTATION_PROGRESS.md` (this file).
- [ ] Remaining audit docs: `DATABASE.md`, `API.md`, `ACCOUNTING_RULES.md`, `ANDROID.md`, `NOTIFICATION_MONITORING.md`, `OFFLINE_SYNC.md`, `SECURITY.md` — to be written as their phases land.

## Phase 2 — Backend foundation 🟡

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
| Sessions, devices, refresh rotation | ✅ | `users`, `sessions`, `devices` tables; migration `0003_slippery_scalphunter.sql`; device upsert on register/login |
| Validation middleware | ✅ | `validateBody` (`server/src/middleware/validate.ts`) on every auth route |
| Rate limiting, security headers | ✅ | Fixed-window limiter on `/api/v1/auth`; helmet defaults (CSP off because the SPA is served from the same process) |
| Server tests | ✅ | 7 auth tests (`node:test` + `fetch`), in-memory store, no database needed |
| Auth migration applied to Neon | ⬜ | SQL generated; needs `DATABASE_URL` and `npm run db:migrate` |

## Phase 3 — Database and migration ⬜

- [ ] Target Drizzle schema (users, sessions, devices, accounts, ledger, imports, sync)
- [ ] Neon provisioned and migrations applied
- [ ] Supabase snapshot and data copy
- [ ] Balance carry-over and reconciliation
- [ ] Row-count and ownership verification
- [ ] Regression fixture on new database

## Phase 4 — Financial engine ⬜

- [ ] Double-entry posting with balanced legs
- [ ] Idempotency keys and transaction references
- [ ] Reversal-and-replacement instead of edit/delete
- [ ] Fuliza reconciliation inside the engine (once)
- [ ] Net worth / M-Pesa availability calculations server-side
- [ ] Audit logging per posting
- [ ] Snapshot resets without history loss
- [ ] Interest accrual service + idempotent daily job

## Phase 5 — Web migration ⬜

- [ ] Typed API client
- [ ] Replace `useFinance`/`useFood` Supabase calls
- [ ] Replace auth with Express sessions
- [ ] Preserve cache persistence and outbox against the API
- [ ] Move to IndexedDB (current cache is localStorage)
- [ ] Verify all existing pages and workflows

## Phase 6 — Android application 🟡

- [x] Java + XML project scaffold under `apps/android` (Gradle, manifest, `MainActivity`, theme, strings)
- [x] `docs/ANDROID_DESIGN_AUDIT.md` — web mobile tokens, screen map, gap analysis
- [x] Design system resources: semantic light/dark palette, dimens, type appearances, card/button/field/pill styles, Material 3 theme
- [ ] First successful Gradle build / device install
- [x] Navigation shell (56dp top bar, scrollable 7-item bottom nav, fragment destinations)
- [x] Launcher icon from the web logo (legacy, round, adaptive)
- [x] Bundled Inter / Space Grotesk / JetBrains Mono (instanced, Latin subset)
- [ ] Inbox badge on the Messages tab (needs a pending count from the API)
- [ ] Remaining reusable components (stat tile, list row, empty/loading/error states)
- [ ] Screen bodies connected to a repository layer
- [ ] Auth, Retrofit/OkHttp client, repository layer
- [ ] SQLite persistence and WorkManager sync
- [ ] Dashboard, accounts, transactions, M-Pesa, reports, food, settings
- [ ] APK build pipeline and download route

## Phase 7 — M-Pesa ingestion ⬜

- [ ] Deterministic parser in `server/src/modules/mpesa`
- [ ] AI assistance endpoint (suggest only)
- [ ] Import review inbox endpoints
- [ ] MacroDroid webhook on Express with credential rotation
- [ ] Notification listener, app picker, filtering, local queue
- [ ] Physical-device verification

## Phase 8 — Offline synchronisation ⬜

- [ ] `/api/v1/sync/push` and `/pull`
- [ ] Operation UUIDs, idempotency, conflict states
- [ ] Web outbox replay against the API
- [ ] Android SQLite queue + WorkManager

## Phase 9 — Deployment ⬜

- [ ] Render service (Express + built SPA + APK)
- [ ] Production env vars and migrations
- [ ] APK hosting at `/apps/ledger.apk`
- [ ] Health and endpoint verification

## Phase 10 — Final verification ⬜

- [ ] Full test suites (web, server, Android)
- [ ] Migration integrity and regression fixture
- [ ] Both clients against one backend
- [ ] Offline and notification tests
- [ ] Deployment documentation

---

## Known issues carried forward

| Issue | Status |
| --- | --- |
| Web lint reports 30 pre-existing errors (`no-explicit-any`, `require()` in Tailwind config) | Open — unchanged by the restructure |
| Drizzle `schema.ts` is a blank stub, so Drizzle cannot diff the real schema | Open — resolved by the Phase 3 target schema |
| Transactions can be edited/deleted in place | Open — resolved by the Phase 4 ledger |
| Stale `bun.lockb`, `package.json.backup`, `package-lock.json.backup` at root | Open — decide whether to delete |
| Auth rate limiter is per-process memory, so limits do not hold across instances | Open — needs a shared store when the API scales beyond one process |
| `drizzle-kit generate` only resolves `drizzle-orm` after it is installed into `server/node_modules`; npm left it nested and the kit resolves from the repo root | Open — root `drizzle-orm` install hits an existing React peer conflict; generation was run with the kit inside `server/node_modules` |
| Two APK copies (`public/ledger.apk`, `src/assets/base.apk`) are byte-identical and belong to an unrelated app (`com.app.soldjar`, Kotlin + ads) | Open — they are not a build of this project and should be replaced or removed once a real APK exists |
| Snapshot reset zeroes balances without reverse entries | Open — resolved by Phase 4 snapshots |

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
| 2026-12-05 | Android resource references | All `@color`/`@dimen`/`@drawable`/`@style`/`@bool`/`@font` references resolve to defined resources; no APK build or screenshot verification possible here |
| 2026-12-05 | `npm run typecheck` (server, after auth) | pass |
| 2026-12-05 | `npm test -w @mfc/server` | 7/7 auth tests pass (register, duplicate, login, rotation, replay, logout, validation, `/me`) |
| 2026-12-05 | `npm run db:generate -w @mfc/server` | generated `0003_slippery_scalphunter.sql` (users, sessions, devices + indexes/FKs); not applied — no `DATABASE_URL` |
