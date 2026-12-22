# My Financial Compass

My Financial Compass is a personal finance dashboard for tracking cash, investments, debts, receivables, and transactions in one place. It is designed to make financial data easier to reconcile and understand, with specific support for Kenyan M-Pesa SMS imports and Fuliza overdraft accounting.

## What it does

- Tracks cash, investment, debt, and receivable accounts, including interest-bearing MMF accounts and credit limits.
- Records and reviews income, expenses, transfers, loans, and other transactions.
- Imports M-Pesa SMS messages from pasted text or from an Android phone via a webhook, with AI-assisted parsing before anything is saved.
- Separates Fuliza from external debt while keeping the M-Pesa balance synchronized.
- Calculates total debt, available M-Pesa balance, and net worth using consistent accounting rules.
- Provides reports, receivables aging, spending views, and a food budget view.
- Keeps working when the backend is unavailable: cached queries and queued writes are replayed when it returns.
- Includes public product pages and technical documentation.

## Public pages

The site can be visited without signing in:

- `/` - Landing page
- `/apps` - Applications and downloads
- `/Documentation` - Ledger, M-Pesa, and MacroDroid setup guide
- `/auth` - Sign in and account creation

The Android Ledger APK is available from the Apps page and is served as `apps/web/public/ledger.apk`. It is a debug-signed build that points at the production API (`https://my-financial-compass.onrender.com`).

APK releases are tracked in `apps/web/src/content/apkReleases.ts` (version, build, date, size, SHA-256, notes). Each version is kept at `apps/web/public/apk/ledger-<version>.apk`, and `/ledger.apk` always serves the newest file. The Apps page lists every version.

## Authenticated application

After signing in, the main application is available at `/app`:

- **Dashboard** (`/app`) - Net worth, M-Pesa availability and Fuliza usage, monthly KPIs, 30-day cash flow, top spending categories, and recent transactions.
- **Accounts** (`/accounts`) - Manage cash, investment, debt, and receivable accounts; accrue interest on MMF accounts; reset balances with snapshots.
- **Transactions** (`/transactions`) - Review, edit, complete, and delete recorded transactions.
- **Messages** (`/import`) - Parse M-Pesa messages with AI, review the parsed rows, and confirm imports. Also shows the phone webhook inbox. `/inbox` redirects here.
- **Reports** (`/reports`) - Receivables aging buckets and generated insights.
- **Food** (`/food`) - Meal combos, food logging, and budget-mode guidance.
- **Documentation** (`/Documentation`) - The same public guide, available inside the app.

## Architecture

The repository is split into two workspace packages: `apps/web` (the Vite React SPA) and `server` (an Express + Drizzle API on Neon). Both the web app and the Android client use the same API: the browser holds the JWT pair issued by `/api/v1/auth`, and the server owns `/api/v1`, `/health`, and serves the built SPA from `apps/web/dist` when one exists. The Supabase client, edge functions and migrations have been removed; Neon is the only database.

```text
┌────────────────────────────── Browser (React SPA) ──────────────────────────────┐
│  Routes / pages        Components (shadcn/ui, AppLayout, ProtectedRoute)        │
│  Hooks (useFinance, useFood, useAuth, useBackendStatus, useOutboxFlusher)       │
│  Shared logic (finance.ts, fuliza.ts, outbox.ts, queryPersister.ts)             │
└───────────────┬──────────────────────────────────────────────┬──────────────────┘
                │ fetch + JWT (lib/api.ts)                     │ localStorage
                ▼                                              ▼
┌──────────────────── Express API ─────────────────────┐  ┌─────────────────────┐
│  /api/v1/auth         JWT pair, OTP email verification │  │  React Query cache  │
│  /accounts            list, create, delete, snapshots  │  │  (7-day persistence)│
│  /transactions        list, create, batch, edit, delete│  │  Outbox queue       │
│  /categories          list + default seed              │  │  (queued writes)    │
│  /mpesa/parse         message parsing (no inserts)     │  └─────────────────────┘
│  /sms-inbox           webhook inbox + ledger key       │
│  /food, /reports, /dashboard                           │
└───────────────┬────────────────────────────────────────┘
                ▼
┌──────────────── Neon Postgres ────────────────┐
│  users (verified), accounts, categories,      │
│  transactions, account_snapshots, sms_inbox   │
└───────────────────────────────────────────────┘
```

### Frontend layers

- **Routing** (`apps/web/src/App.tsx`): public routes plus a protected `/app` layout. Heavy pages (`Accounts`, `Transactions`, `ImportSMS`, `Reports`, `Food`, `Documentation`) are lazy-loaded behind a `Suspense` fallback.
- **Providers**: `PersistQueryClientProvider` (React Query with localStorage persistence), `ThemeProvider`, `TooltipProvider`, `AuthProvider`, and the Sonner/toast outlets.
- **Data access** (`apps/web/src/hooks/useFinance.ts`, `useFood.ts`): React Query hooks for accounts, categories, transactions, and food data, with mutations for create/update/delete/batch import.
- **Domain logic** (`apps/web/src/lib/finance.ts`, `fuliza.ts`): pure, testable helpers for totals, net worth, M-Pesa availability, Fuliza facts extraction, and reconciliation.
- **Offline layer**: `queryPersister.ts` persists the React Query cache; `outbox.ts` queues failed writes per user; `useBackendStatus` pings the backend and drives `BackendStatusPill` in the sidebar.
- **Backend integration** (`apps/web/src/lib/api.ts`): fetch client with refresh-on-401, token storage, `ApiError` codes, and a `VITE_API_URL` base so the SPA can point at any API deployment.

### M-Pesa ingestion

Two independent paths feed the same reviewed import screen:

1. **Paste or share text.** `ImportSMS` posts raw messages to `POST /api/v1/mpesa/parse`. The deterministic server parser extracts refs, amounts, counterparties, dates and suggested categories, returns warnings/errors, and never writes to the database. The client confirms rows before inserting them through `/transactions/batch`.
2. **Android webhook.** MacroDroid (or the Ledger APK) posts SMS to `POST /api/v1/sms-inbox/webhook` with an `x-ledger-key` header and `{ message, sender }` body. The server resolves the key against `sms_webhook_keys` and inserts pending rows into `sms_inbox`; the app polls the inbox and adds selected messages to the parser.

### Offline-first behaviour

- React Query keeps a 7-day persisted cache (`finance-cache-v1`), with last-good data retained via `placeholderData` while offline.
- Writes that fail with a network-style error are appended to a per-user localStorage outbox (`finance-outbox-v1:<userId>`). Optimistic rows are marked `_pending`.
- `useOutboxFlusher` retries on mount, on the browser `online` event, and every 20 seconds, with up to 8 attempts per entry and stored `lastError`.
- `useBackendStatus` distinguishes `online`, `degraded` (backend responding with errors), and `offline` (network failure or `navigator.onLine === false`), and the sidebar pill shows offline state or pending-sync count.

## Accounting rules

### Debt

Every account with `type === "debt"` contributes to total debt. Stored balances are converted to absolute values so both positive and negative debt balances represent the amount owed:

```ts
const totalDebt = accounts
  .filter((account) => account.type === "debt")
  .reduce((sum, account) => sum + Math.abs(Number(account.balance) || 0), 0);
```

### Fuliza and net worth

Fuliza is identified using the shared `isFuliza()` classification helper (name or subtype matching `/fuliza/i`), not by assuming that every debt account is Fuliza. A negative M-Pesa cash balance already represents the Fuliza overdraft, so Fuliza is excluded from the debt deduction when net worth is calculated. External debt accounts are deducted separately.

```text
net worth =
  total cash
  + total investments
  + total receivables
  - external debt
```

### M-Pesa available balance

- A negative M-Pesa balance is shown unchanged.
- A positive M-Pesa balance is reduced only by outstanding Fuliza.
- External debts do not affect M-Pesa availability.

The database trigger `tg_auto_fuliza_balance()` keeps Fuliza mirrored to the M-Pesa balance: after any transaction on the M-Pesa cash account, the Fuliza debt balance is set to `LEAST(0, mpesa_balance)`. It does not modify external debt accounts.

### Fuliza import reconciliation

`apps/web/src/lib/fuliza.ts` deterministically extracts Fuliza facts from SMS (`Fuliza M-PESA amount`, access fee, reported outstanding, limits, auto-repay notices) without AI. The importer compares the SMS-reported outstanding total with the balance implied by stored Fuliza plus the rows being applied, and surfaces mismatches beyond a KES 1.00 tolerance. Fuliza debt legs are not created by the parser or importer — the trigger owns them, which avoids double-counting.

### Balances and snapshots

`reset_user_accounts()` copies all of a user's account balances into `account_snapshots` (with an optional note and total net worth) and then sets balances to 0. Transaction history is preserved. Account balances should otherwise be changed through the application or approved database workflows.

## Data model

| Table | Purpose |
| --- | --- |
| `accounts` | Cash, investment, debt, and receivable accounts; holds `subtype`, MMF `interest_rate`, and `credit_limit`. |
| `categories` | Income/expense categories seeded per user. |
| `transactions` | Signed amounts, optional `mpesa_ref`, `raw_message`, `metadata`, `pending`/`completed` status, and source. |
| `audit_log` | Row-level audit trail written by triggers. |
| `foods`, `meal_combos` | Food budgeting catalogues and saved meal combinations. |
| `account_snapshots` | Point-in-time balance snapshots created on reset (read-only to users). |
| `sms_inbox` | Messages delivered by the phone webhook, with `pending`/`approved`/`dismissed` status. |
| `sms_webhook_keys` | One per-user webhook token used to authenticate MacroDroid. |

Key database functions and triggers:

- `apply_txn_balance` applies transaction amounts to account balances.
- `trg_auto_fuliza_balance` / `tg_auto_fuliza_balance()` mirror M-Pesa overdraft into the Fuliza debt account.
- `accrue_interest_for_account(p_account_id)` posts interest for MMF accounts.
- `ensure_user_categories(p_user_id)` creates missing default categories.
- `reset_user_accounts(p_note)` snapshots and zeros balances.

All user tables use row-level security scoped to `auth.uid()`. Service-role access is limited to the edge functions.

## Technology

- React 18 and TypeScript
- Vite (SWC React plugin)
- React Router
- Tailwind CSS and shadcn/ui components
- TanStack React Query with persisted query data
- Supabase client, PostgreSQL migrations, and Deno edge functions
- Drizzle ORM and Drizzle Kit for tooling-side schema migrations
- Recharts, React Markdown, Zod, React Hook Form
- Vitest, Testing Library, and jsdom

## Getting started

### Requirements

- Node.js 20.11 or newer
- npm
- A Supabase project for authenticated application data
- A Neon Postgres database and `DATABASE_URL` for the Express server (optional for web-only work)

### Install dependencies

```bash
npm install
```

### Configure environment variables

Copy the example file and fill in the Neon connection string and JWT secrets:

```bash
cp .env.example .env
```

The API needs:

```dotenv
DATABASE_URL=postgres://...neon.tech/neondb?sslmode=require
JWT_ACCESS_SECRET=...
JWT_REFRESH_SECRET=...
RESEND_API_KEY=...
RESEND_FROM_EMAIL=no-reply@your-domain.com
```

When `RESEND_API_KEY` and `RESEND_FROM_EMAIL` are set, signup requires the emailed 6-digit code and unverified accounts cannot sign in. Leave them empty for local work and new accounts are confirmed immediately.

`RESEND_FROM_EMAIL` must use a domain verified in Resend with its SPF/DKIM records — Resend rejects unverified senders such as `@gmail.com` with a 403 and the signup fails. Until a domain is verified, the sandbox sender `"Ledger <onboarding@resend.dev>"` works but only delivers to the Resend account owner's own address. The web app reads the API base from `VITE_API_URL` (default `http://localhost:3001/api/v1`); only `VITE_`-prefixed variables are exposed to the browser.

The server loads the root `.env` on startup, and the webhook URL shown on the Messages page is `${VITE_API_URL}/sms-inbox/webhook`.

Never commit `.env`, service-role keys, database passwords, or other credentials. The repository intentionally tracks only `.env.example`.

### Run the development servers

```bash
npm run dev          # web app + API together
npm run dev:web      # Vite only, http://localhost:8080
npm run dev:server   # Express only, http://localhost:3001
```

The web app runs on port `8080`; the API runs on port `3001` (change with `PORT`).

### Configure Vercel

For a Vercel deployment (root directory `apps/web`), set `VITE_API_URL` to the deployed API's `/api/v1` URL under Settings > Environment Variables for Preview and Production, then redeploy. Vite embeds `VITE_*` values into the browser bundle at build time, so changing them requires a new deployment. `apps/web/vercel.json` rewrites SPA routes such as `/Documentation` to `index.html`.

Sign-in and every authenticated feature require a reachable API and `DATABASE_URL` on the server; there is no browser-side database access any more.

### Apply database migrations

```bash
npm run db:migrate -w @mfc/server
```

`server/scripts/migrate.mjs` applies the SQL files in `server/drizzle/migrations` in order through `@neondatabase/serverless`, records them in `public._app_migrations`, and baselines the pre-existing Drizzle migrations when it finds an existing `users` table. Use `-- --dry-run` to see the plan without touching the database.

## Available commands

```bash
npm run dev          # Start the web app and API together
npm run dev:web      # Start the Vite development server on port 8080
npm run dev:server   # Start the Express API on port 3001
npm run build        # Build the web app, then compile the server
npm run build:web    # Production build of the web app
npm run build:server # Compile the server to server/dist
npm start            # Run the compiled server (serves the built SPA)
npm run lint         # Run ESLint for the web app
npm test             # Run the web test suite once
npm run typecheck    # Type-check the server and web app
npm run db:generate  # Generate Drizzle migrations in server/drizzle (drizzle-kit)
npm run db:migrate   # Apply SQL migrations to Neon via server/scripts/migrate.mjs
```

## Project structure

```text
apps/
  android/            Native Java + XML Android client (scaffold; see apps/android/README.md)
  web/                Vite React application
    src/
      components/     Shared UI, layouts, navigation, status pill, route protection
      content/        Public documentation content
      hooks/          Authentication, theme, data, backend status, outbox hooks
      lib/            API client, finance/Fuliza calculations, outbox, cache persister, utilities
      pages/          Public and authenticated route pages
      test/           Test setup and M-Pesa SMS fixtures
    public/           Static assets, including the Ledger APK
    index.html        Vite entry document
server/               Express API
  src/
    config/           Validated environment configuration
    db/               Neon + Drizzle client
    middleware/       Error handling and 404 handling
    routes/           /health and /api/v1 routers
    app.ts            Express app factory (CORS, JSON, SPA serving)
    index.ts          HTTP listener and graceful shutdown
  drizzle/            Drizzle schema and migrations
  drizzle.config.ts   Drizzle Kit configuration
docs/                 Audit, architecture, migration plan, and implementation progress
```

The root `package.json` defines npm workspaces for `apps/web` and `server`. The central accounting helpers are in [`apps/web/src/lib/finance.ts`](./apps/web/src/lib/finance.ts), with Fuliza parsing in [`apps/web/src/lib/fuliza.ts`](./apps/web/src/lib/fuliza.ts). Regression tests live in `apps/web/src/lib/finance.test.ts` and `apps/web/src/lib/fuliza.test.ts`.

## Testing the accounting calculations

The regression suite covers the Fuliza and debt edge cases, including:

- M-Pesa cash: `-600`
- Fuliza debt: `-600`
- External debt: `1,600`
- Other cash: `5,000`
- Investments: `2,000`
- Receivables: `500`

Expected results:

| Metric | Expected value |
| --- | ---: |
| Total debt | KES 2,200 |
| Total cash | KES 4,400 |
| Total investments | KES 2,000 |
| Total receivables | KES 500 |
| Net worth | KES 5,300 |
| M-Pesa available | -KES 600 |

Run the focused tests with:

```bash
npm test -- src/lib/finance.test.ts
npm test -- src/lib/fuliza.test.ts
```

## Database and migrations

- [`server/drizzle/migrations`](./server/drizzle/migrations) - the authoritative schema for Neon: accounts, transactions, categories, account snapshots, SMS inbox and webhook keys, users/sessions/devices, and the email-verification columns.
- [`server/src/db/schema.ts`](./server/src/db/schema.ts) - the Drizzle schema those migrations are generated from. Apply pending SQL with `npm run db:migrate -w @mfc/server`.

Authorization is enforced by `requireAuth` on every `/api/v1` route, which scopes all rows to the JWT's `userId`; there is no RLS layer any more.

Account balances are adjusted by the transaction endpoints themselves. Do not edit balances or transaction history to change a displayed calculation.

## Documentation

Project architecture, audit, migration plan, and phase-by-phase progress are tracked in [`docs/`](./docs).

The complete M-Pesa SMS and MacroDroid setup guide is maintained in [`apps/web/src/content/ledger-mpesa-sms-guide.md`](./apps/web/src/content/ledger-mpesa-sms-guide.md) and rendered on the public Documentation page.

## Contributing

1. Create a focused branch for the change.
2. Keep financial calculations in shared helpers where possible.
3. Add regression tests for changes to accounting behavior.
4. Run `npm run lint`, `npm test`, `npm run typecheck`, and `npm run build`.
5. Do not commit environment files, credentials, generated secrets, or private user data.

## License

No license has currently been specified for this repository.
