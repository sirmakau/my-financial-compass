# Project Audit — My Financial Compass

Audit date: 2026-12-05
Scope: repository as it exists on the `main` working tree, including the new monorepo split into `apps/web` and `server`.

This document describes what actually exists. It does not describe the target architecture; see `ARCHITECTURE.md` for that and `MIGRATION.md` for the path between them.

---

## 1. Repository inventory

| Area | Location | State |
| --- | --- | --- |
| Web app | `apps/web` | Working Vite + React 18 + TypeScript SPA, ~70 components, 11 route pages |
| Express server | `server` | New scaffold: `/health`, `/api/v1` root, CORS, error handling, Neon/Drizzle client, env validation. No business endpoints yet |
| Supabase schema | `supabase/migrations` | 18 migrations, authoritative for the live database |
| Supabase Edge Functions | `supabase/functions` | `parse-mpesa` (AI parsing, 339 lines) and `sms-webhook` (MacroDroid ingestion, 45 lines) |
| Drizzle track | `server/drizzle` | 3 migrations (`account_snapshots`, `sms_inbox`/`sms_webhook_keys`, Fuliza mirror) + metadata |
| Android app | `apps/android` | Gradle + Java/XML scaffold only (manifest, `MainActivity`, theme). No features, and no device build has been run. Distributed APKs remain prebuilt binaries (`apps/web/public/ledger.apk`, `apps/web/src/assets/base.apk`) |
| Docs | `README.md`, `apps/web/src/content/ledger-mpesa-sms-guide.md` | README covers current behaviour; no `docs/` existed before this audit |
| Tests | `apps/web/src/**/*.test.ts` | 3 files, 18 tests (finance 3, Fuliza 14, example 1) |
| CI / deployment | — | No CI workflow, no Render config, no Dockerfile. README documents Vercel and Supabase only |

Toolchain: Node 20.11+, npm workspaces (`apps/web`, `server`). Vite 8, React 18, TypeScript 5.8, Tailwind 3, shadcn/ui, TanStack Query 5, React Router 7, Vitest 5, jsdom.

---

## 2. What the web app actually does

### Public routes
`/`, `/apps`, `/Documentation`, `/auth`. These render without Supabase credentials; `isSupabaseConfigured` gates sign-in and authenticated features.

### Authenticated routes
`/app` (dashboard), `/accounts`, `/transactions`, `/import`, `/inbox` (redirects to `/import`), `/reports`, `/food`, plus `/Documentation` inside the app shell. `ProtectedRoute` redirects unauthenticated users to `/auth`.

### Data access
All reads and writes go directly from the browser to Supabase using `supabase-js` and RLS. The surface is:

| Operation | Call site |
| --- | --- |
| Accounts list/create/delete | `useFinance.ts` → `accounts` |
| Account interest accrual | `rpc("accrue_interest_for_account")` |
| Categories list/create/seed | `categories`, `rpc("ensure_user_categories")` |
| Transactions list/create/update/delete/batch | `transactions` (8 call sites) |
| Receivable payments, debt payments | `transactions` with metadata |
| SMS inbox list/approve/dismiss | `sms_inbox` (5 call sites) |
| Webhook key issue/rotate | `sms_webhook_keys` (2 call sites) |
| Balance reset | `rpc("reset_user_accounts")` |
| Snapshots | `account_snapshots` |
| Food catalogue and combos | `foods`, `meal_combos`, `rpc("ensure_food_seed")` |
| Insights | client-side aggregation over transactions/accounts |

### Offline behaviour
- React Query cache persisted to `localStorage` under `finance-cache-v1`, 7-day retention, version buster `v1`.
- Failed network-style writes appended to a per-user outbox (`finance-outbox-v1:<userId>`), max 8 attempts, retried on mount, on `online`, and every 20 s by `useOutboxFlusher`.
- `useBackendStatus` pings every 25 s and reports `online` / `degraded` / `offline` in `BackendStatusPill`.
- There is **no IndexedDB** usage today, despite the target requirement.

### M-Pesa ingestion
1. `ImportSMS` posts raw text to the `parse-mpesa` edge function. The function calls the Lovable AI gateway (`google/gemini-2.5-flash`) with tool-call output, validates sign conventions/references/dates/duplicates, and returns suggestions. It never writes financial rows.
2. MacroDroid posts to `sms-webhook` with `x-ledger-key` (or `token` in the body). The function resolves the key against `sms_webhook_keys` with the service role, filters non-financial messages, and inserts into `sms_inbox`; dedupe is `(user_id, md5(body))`.
3. Manual entry exists through `QuickAddTransaction`.

---

## 3. What works

- Authentication, session handling, protected routing, and preview-safe auth storage.
- Full account/transaction/category CRUD against Supabase with optimistic cache updates.
- Server-side balance mutation through `apply_txn_balance`; audit trail through `tg_audit`.
- Fuliza rules: mirrored `LEAST(0, mpesa_balance)` trigger, shared `isFuliza()` classification, tolerance-based SMS reconciliation in `apps/web/src/lib/fuliza.ts`.
- Net-worth, total-debt, and M-Pesa-available calculations in `apps/web/src/lib/finance.ts`, covered by regression tests that match the required fixture values.
- Offline cache + write outbox + backend status indicator.
- M-Pesa AI parsing with server-side validation; MacroDroid inbox with idempotent inserts.
- Food catalogue, meal combos, and "log meal as transaction".
- Build, typecheck, and the 18 existing tests pass after the monorepo split.

## 4. What is incomplete or missing

| Gap | Impact |
| --- | --- |
| No Express business endpoints | The server cannot yet replace Supabase; only `/health` and `/api/v1/` root exist |
| No server-side auth (JWT/sessions) | Web still depends on Supabase Auth; Android has nothing to authenticate against |
| No double-entry ledger | Balances are a single mutable `accounts.balance` column updated by a trigger; no journal, no reversal trail |
| Transactions are editable/deletable in place | Violates the "post, then reverse" requirement; audit rows exist but history can be rewritten |
| Android client has no features | Only the Gradle/manifest/activity scaffold exists; the shipped APK is still a prebuilt artifact |
| No notification listener | Notification monitoring does not exist |
| No MacroDroid endpoint on Express | Webhook remains a Supabase edge function |
| No sync push/pull API | Multi-device offline sync is not implemented |
| No IndexedDB | Web offline relies on localStorage only |
| No `packages/shared-types` or `api-contract` | Backend and web types are maintained separately (`integrations/supabase/types.ts`) |
| No scheduled jobs | Daily MMF interest accrual exists as a function but is invoked manually from the Accounts page |
| No CI, Render config, or APK pipeline | Deployment story is documentation only |
| No server tests | Health handler, env validation, and error middleware are untested |

## 5. Duplication and inconsistencies

- **Two migration tracks** (`supabase/migrations` and `server/drizzle/migrations`) that both claim to own schema changes. Drizzle's `schema.ts` is blank, so Drizzle cannot currently diff the real schema; its migrations are hand-added SQL.
- **Two balance-mutation paths**: the `apply_txn_balance` trigger, and `reset_user_accounts`, which zeroes balances without reversing transactions.
- **Fuliza rules exist twice**: in SQL (`tg_auto_fuliza_balance`) and in TypeScript (`finance.ts`, `fuliza.ts`). The fixtures assert the TypeScript side only.
- **Two APK copies**: `apps/web/public/ledger.apk` and `apps/web/src/assets/base.apk`.
- `package.json.backup` and `package-lock.json.backup` remain at the root and no longer match the workspace manifests.
- The old root `bun.lockb` is stale; the project installs with npm workspaces now.

## 6. Supabase dependency map

| Dependency | Used by | Replacement needed |
| --- | --- | --- |
| Supabase Auth (`auth.users`, sessions) | Web `useAuth`, `ProtectedRoute`, RLS owner checks | Express auth (register/login/refresh/logout/me) + token storage |
| PostgREST CRUD | All hooks | REST endpoints under `/api/v1` |
| RLS policies (`auth.uid() = user_id`) | Every table | Server-side ownership checks in repositories/services |
| Triggers `apply_txn_balance`, `tg_audit`, `tg_auto_fuliza_balance`, `set_updated_at` | All balance/audit behaviour | Accounting engine + audit log inside DB transactions |
| RPCs `accrue_interest_for_account`, `ensure_user_categories`, `reset_user_accounts`, `ensure_food_seed` | Web hooks | Server services/endpoints |
| Edge Functions `parse-mpesa`, `sms-webhook` | Import flows | Express modules + deterministic parser |
| `sms_webhook_keys` | MacroDroid auth | Server-issued device/webhook credentials |
| Storage | Not used | — |

## 7. Data the migration must preserve

`accounts`, `categories`, `transactions`, `audit_log`, `account_snapshots`, `foods`, `meal_combos`, `sms_inbox`, `sms_webhook_keys`, plus every `auth.users` identity that owns rows.

Critical invariants to verify after copying:

- `accounts.balance == SUM(transactions.amount)` per account (before any new posting), except where snapshots deliberately reset balances.
- Every row's `user_id` maps to a migrated user; no orphans.
- `mpesa_ref` uniqueness per user is preserved.
- Fuliza debt balance equals `LEAST(0, mpesa_balance)` at migration time.
- Row counts per table match before and after.

## 8. Migration risks

1. **Auth identity migration.** Supabase `auth.users` hashes cannot be exported; users must either reset passwords or be migrated with a forced-reset flow. Choosing badly can lock everyone out.
2. **Balance semantics.** Reconstructing `accounts.balance` from transactions will disagree with balances that were reset by snapshots or manually adjusted. The migration must carry current balances as opening balances, not derive them.
3. **Double-counting Fuliza.** The trigger and client both own Fuliza rules. Moving posts into an engine while leaving the trigger active risks double application.
4. **Unique references.** `uniq_mpesa_ref_per_user` and a later `(user, account, amount)` index coexist; dedupe scope must be decided before import endpoints are written.
5. **Row-level security removal.** Authorization becomes the server's responsibility; any missed filter leaks cross-user data.
6. **ID compatibility.** UUID text IDs migrate cleanly, but any client-held IDs (offline outbox entries, cached query data) must remain valid or be invalidated deliberately.
7. **Date/time.** All timestamps are `timestamptz`; the Android client and server must agree on UTC handling.
8. **Edge function secrets.** `LOVABLE_API_KEY`, `SUPABASE_SERVICE_ROLE_KEY`, and webhook tokens are environment-bound and must be re-provisioned, not copied into source.

## 9. Audit conclusion

The web application is functional and its accounting rules are well-defined and tested. Everything backend-side is Supabase-coupled: auth, authorization, balance mutation, audit, imports, and scheduled interest. The only new backend asset is the Express scaffold. The Android application is missing entirely, and the offline story is localStorage-only.

Phase 1 findings are complete; implementation should proceed with the backend foundation (Phase 2) before any frontend data migration.
