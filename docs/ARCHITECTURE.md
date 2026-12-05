# Architecture — My Financial Compass

This document has two parts: what runs today, and the target shape the project is moving toward. Anything under "Target" is not implemented yet unless `IMPLEMENTATION_PROGRESS.md` says otherwise.

---

## 1. Current architecture (implemented)

```text
┌──────────────────────────── apps/web (React SPA) ────────────────────────────┐
│  React Router pages        shadcn/ui components        ThemeProvider          │
│  TanStack Query (persisted to localStorage, 7-day, v1 buster)                 │
│  useFinance / useFood / useAuth / useBackendStatus / useOutboxFlusher         │
│  lib/finance.ts, lib/fuliza.ts, lib/outbox.ts, lib/queryPersister.ts          │
└───────────────┬──────────────────────────────────────────────┬───────────────┘
                │ supabase-js: auth + PostgREST + RPC          │ localStorage
                ▼                                              ▼
┌──────────────────────────── Supabase ──────────────────────┐  ┌──────────────┐
│ Postgres + RLS (18 migrations)                             │  │ Query cache  │
│ Triggers: apply_txn_balance, tg_audit, tg_auto_fuliza_balance│  │ Outbox queue │
│ RPCs: accrue_interest_for_account, ensure_user_categories, │  │ Status state │
│       reset_user_accounts, ensure_food_seed                │  └──────────────┘
│ Edge Functions: parse-mpesa (AI), sms-webhook (MacroDroid) │
└────────────────────────────────────────────────────────────┘

server/ (Express scaffold, not yet used by the web app)
  /health, /api/v1/ root, CORS, JSON parsing, error/404 handlers,
  env validation, lazily configured Neon + Drizzle client,
  optional static serving of apps/web/dist with SPA fallback.
```

### Request paths today

- **Reads/writes:** browser → Supabase PostgREST, authorized by RLS.
- **Balance changes:** browser insert/update/delete on `transactions` → `apply_txn_balance` trigger updates `accounts.balance` → `trg_auto_fuliza_balance` mirrors M-Pesa overdraft into the Fuliza debt account.
- **Imports:** browser → `parse-mpesa` edge function → AI suggestion → browser confirms → PostgREST insert. Phone → `sms-webhook` → `sms_inbox` → browser polls and parses.
- **Offline:** writes fail → outbox → replay when `online` or on the 20 s timer.

### Repository layout (current)

```text
apps/web/        Vite SPA (src, public, index.html, frontend configs)
apps/android/    Native Java + XML Android client (Gradle scaffold, launcher activity)
server/          Express + Drizzle API scaffold; owns server/drizzle migrations
supabase/        Legacy Postgres migrations and Deno edge functions
docs/            Audit, architecture, migration and progress documents
package.json     npm workspaces root: apps/web, server
```

---

## 2. Target architecture

One Express/TypeScript backend is the single source of truth for financial calculations and posted transactions. One Neon Postgres database serves web and Android. Supabase is retired only after data and behaviour are verified on the new stack.

```text
            ┌────────────┐        ┌──────────────┐
            │  Web SPA   │        │ Android (Java)│
            │ apps/web   │        │ apps/android  │
            └─────┬──────┘        └──────┬────────┘
                  │ HTTPS /api/v1        │ HTTPS /api/v1
                  └──────────┬───────────┘
                             ▼
                   ┌───────────────────┐
                   │ Express (server/) │
                   │ routes → auth →   │
                   │ validation → ctrl │
                   │ → services → repos│
                   └─────────┬─────────┘
                             ▼
                   ┌───────────────────┐
                   │ Neon PostgreSQL   │
                   │ Drizzle ORM       │
                   │ double-entry      │
                   │ ledger + audit    │
                   └───────────────────┘
```

### Backend layering (mandatory)

```text
HTTP request → route → auth middleware → Zod validation → controller
            → domain service (financial rules, DB transaction)
            → repository (Drizzle) → PostgreSQL
```

Controllers never contain financial rules. Only services may post journal entries. Every balance-affecting operation runs in a database transaction.

### Planned server modules (`server/src`)

```text
config/        env (done), constants
db/            connection (done), schema, migrations runner
middleware/    auth, validate, error (partially done), rate limit
modules/       auth, users, accounts, transactions, ledger, categories,
               mpesa, notifications, fuliza, investments, debts,
               receivables, reports, food, sync
services/      accounting engine, interest accrual, fuliza reconciliation
integrations/  AI parser client, MacroDroid webhook, APK hosting
jobs/          daily interest accrual, sync cleanup
```

### Planned packages

- `packages/shared-types` — IDs, enums, DTO shapes shared by web, server, Android.
- `packages/api-contract` — route paths, Zod request/response schemas, error codes.

These do not exist yet; creating them is part of Phase 2/5.

### Android (planned, absent today)

Native Java + XML under `apps/android`. The project scaffold exists (Gradle config, manifest, `MainActivity`, theme) with no finance screens yet. Planned: `NotificationListenerService`, SQLite + repository pattern, WorkManager sync, Retrofit/OkHttp, and Keystore-backed credential storage. The distributed `ledger.apk` is still a prebuilt artifact unrelated to this scaffold.

---

## 3. Accounting design (target)

- `transactions` becomes an immutable posting record; corrections use reversals.
- A double-entry journal (`journal_entries`, `journal_lines`) records debit/credit legs and must balance per entry.
- Idempotency keys prevent duplicate posts from SMS, notifications, webhooks, retries, and sync replay.
- `accounts.balance` is derived and reconciled from journal lines; it is never edited directly by clients.
- Fuliza remains represented by the negative M-Pesa balance and is excluded from external-debt deductions; the existing `LEAST(0, mpesa_balance)` behaviour is preserved inside the engine exactly once.
- Snapshots capture opening balances on reset without deleting history.

See `docs/ACCOUNTING_RULES.md` (to be written in Phase 4) for formulas and worked fixtures.

---

## 4. Non-functional decisions

- **Money:** PostgreSQL `NUMERIC(18,2)`; server-side decimal arithmetic or integer minor units; never floating point for authority.
- **Auth:** Argon2id hashes, short-lived access tokens, rotating refresh tokens, session revocation, device registration, rate limiting.
- **CORS:** `CORS_ORIGIN` is a comma-separated allowlist (implemented).
- **Config:** validated at boot with Zod; the process exits on invalid configuration (implemented).
- **Deployment:** one Render web service builds the SPA, runs Express, and serves the build, `/api/v1`, `/health`, and the APK. Split workers later.
- **Database migrations:** Drizzle Kit from `server/drizzle`; no destructive schema operations on startup.

---

## 5. Constraints

- Preserve the web app's pages, navigation, and visual identity.
- Preserve all existing financial rules and history.
- Keep the Supabase environment intact until migration verification passes.
- Java only for Android; no Kotlin, React Native, Capacitor, or WebView substitute.
- AI may suggest, never post. Notifications may be captured, never auto-posted.
