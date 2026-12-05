# Migration Plan — Supabase to Express + Neon

Goal: move authentication, authorization, financial posting, imports, and reporting from Supabase to the Express API and Neon Postgres **without losing financial history or changing any displayed balance**.

Rules:
- The Supabase project stays live and untouched until verification passes.
- Financial history is copied, never recomputed from scratch.
- Current balances are carried over as opening balances; they are not re-derived from transactions.
- No cutover happens until the regression fixture and reconciliation checks pass.

---

## 1. Migration order

| Step | Work | Blocks |
| --- | --- | --- |
| 1 | Provision Neon and run the target schema through Drizzle | everything |
| 2 | Express auth (register, login, refresh, logout, me) + session/device tables | users, all modules |
| 3 | Copy `auth.users` identities and `public` data | balances, transactions |
| 4 | Accounting engine + double-entry ledger, posting existing transactions as opening/adjustment entries | accounts, reports |
| 5 | Accounts, categories, transactions, reports endpoints | web migration |
| 6 | M-Pesa parsing/import + inbox + webhook on Express | import flows |
| 7 | Fuliza reconciliation moved into the engine | balances |
| 8 | Web data layer switched endpoint by endpoint behind a feature flag | cutover |
| 9 | Parallel run and reconciliation | decommission decision |
| 10 | Retire Supabase (never before step 9 passes) | — |

---

## 2. Schema mapping

| Supabase | Target | Notes |
| --- | --- | --- |
| `auth.users` | `users` + `sessions` + `devices` | Password hashes are not exportable; see §4 |
| `accounts` | `accounts` | Keep UUIDs; `balance` becomes a reconciled projection |
| `categories` | `categories` | Keep UUIDs and `(user_id, name)` uniqueness |
| `transactions` | `transactions` + `journal_entries`/`journal_lines` | Keep UUIDs; amounts become journal legs |
| `audit_log` | `audit_log` | Copy as historical audit; new entries written by services |
| `account_snapshots` | `account_snapshots` | Preserve `accounts_data` JSON and totals |
| `sms_inbox` | `sms_inbox` (+ `mpesa_imports`) | Preserve dedupe semantics |
| `sms_webhook_keys` | `webhook_credentials` / device credentials | Tokens should be rotated, not copied verbatim |
| `foods`, `meal_combos` | `foods`, `meal_combos` | Straight copy; keep check constraints |
| — | `journal_entries`, `journal_lines`, `transaction_references`, `fuliza_reconciliations`, `mpesa_notification_events`, `mpesa_notification_sources`, `investment_records`, `interest_entries`, `debt_records`, `repayment_records`, `receivables`, `receivable_payments`, `food_logs`, `sync_devices`, `sync_operations` | New; see the target domain list in the master prompt |

`accounts` subtyping (`subtype`, `interest_rate`, `credit_limit`, `last_interest_accrued_at`) and `transactions.status`/`completed_at` must be preserved.

---

## 3. Data copy strategy

1. **Snapshot.** `pg_dump` the Supabase database (schema + data) to an encrypted artifact before touching anything.
2. **Provision the target schema** with `npm run db:migrate` against Neon.
3. **Copy in dependency order:** users → accounts → categories → transactions → audit_log → account_snapshots → foods → meal_combos → sms_inbox → sms_webhook_keys.
4. **Preserve identifiers.** Keep existing UUIDs so browser caches, outbox entries, and any client-held references stay meaningful.
5. **Carry balances.** After copying transactions, set `accounts.balance` to the *exported* balance, not `SUM(transactions.amount)`. Record any difference as an opening-balance journal entry so the ledger still balances.
6. **Record counts.** Capture per-table counts and per-account balance checksums before and after.

Copy tools: `pg_dump --data-only` + `psql` into Neon, or a small Node script using Drizzle with batched inserts and `ON CONFLICT DO NOTHING` for re-runs.

---

## 4. Users and authentication

Supabase password hashes are not portable. Choose one policy and document it:

- **A (recommended): forced reset.** Migrate users by id/email, mark `must_reset_password`, and email a reset link. Nobody is locked out silently, and no weak credential handling is introduced.
- **B: temporary credentials.** Issue one-time passwords through a verified channel and force a change at first login.

Do not store plaintext passwords, and do not invent a hash format that cannot be verified later. After migration, register each client device and issue refresh tokens through the new auth module.

---

## 5. Financial semantics to preserve

- **Net worth** = total cash + investments + receivables − external debt. Fuliza is not deducted twice.
- **M-Pesa available** = negative balance shown as-is; positive balance reduced only by outstanding Fuliza.
- **Fuliza mirror** = `LEAST(0, mpesa_balance)` applied exactly once, now by the accounting engine rather than a database trigger.
- **Snapshot resets** zero balances without deleting history.
- **MPesa reference dedupe** stays per user; the dedupe key must be decided before imports are enabled (per-user vs per-user/account/amount).
- **Interests** accrued through `accrue_interest_for_account` must be re-postable idempotently so the daily job cannot double-apply.

Regression fixture that must pass on the new engine before cutover:

| Input | Value |
| --- | ---: |
| M-Pesa cash | −600 |
| Fuliza debt | −600 |
| External debt | 1,600 |
| Other cash | 5,000 |
| Investments | 2,000 |
| Receivables | 500 |

| Expected | Value |
| --- | ---: |
| Total debt | 2,200 |
| Total cash | 4,400 |
| Investments | 2,000 |
| Receivables | 500 |
| Net worth | 5,300 |
| M-Pesa available | −600 |

---

## 6. Behaviour migration map

| Current behaviour | New owner |
| --- | --- |
| RLS `auth.uid() = user_id` | Repository queries scoped by authenticated user id; tests for cross-user access |
| `apply_txn_balance` trigger | Accounting service posting journal entries in a transaction |
| `tg_auto_fuliza_balance` trigger | Fuliza reconciliation service, invoked inside the same transaction |
| `tg_audit` trigger | Audit service writing `audit_log` within the posting transaction |
| `set_updated_at` trigger | Explicit `updated_at` in repository updates |
| `reset_user_accounts` | `POST /api/v1/accounts/reset` (service + snapshot) |
| `accrue_interest_for_account` | Interest service + scheduled job with idempotency key per account/day |
| `ensure_user_categories`, `ensure_food_seed` | Seed services invoked after registration |
| PostgREST CRUD | `/api/v1` endpoints with Zod validation and ownership checks |
| `parse-mpesa` edge function | `server/src/modules/mpesa` deterministic parser first, AI assist second |
| `sms-webhook` edge function | `POST /api/v1/notifications/mpesa` + signed webhook endpoint |
| Supabase Auth | Express sessions/refresh tokens, shared by web and Android |
| localStorage outbox | Same contract, now replaying to the API (web); SQLite queue on Android |

---

## 7. Verification checklist

Run after the copy and again after cutover:

- [ ] Row counts match per table (excluding new tables).
- [ ] `SELECT count(*) FROM accounts a WHERE NOT EXISTS (SELECT 1 FROM users u WHERE u.id = a.user_id)` = 0, and the same for every user-owned table.
- [ ] For each account: exported balance equals the new `accounts.balance`.
- [ ] Sum of debit legs equals sum of credit legs per journal entry.
- [ ] Per-user transaction totals match exported totals.
- [ ] `mpesa_ref` duplicates are zero per user.
- [ ] Fuliza balance equals `LEAST(0, mpesa_balance)` for every user with both accounts.
- [ ] Regression fixture values pass.
- [ ] Cross-user authorization tests fail closed (404/403, never data).
- [ ] Spot-check 10 real users: dashboard totals, recent transactions, report buckets identical before/after.

---

## 8. Cutover and rollback

1. Put the web app behind a `VITE_API_MODE` (or equivalent) flag: `supabase` | `api`.
2. Enable the API path for internal accounts; compare screens side by side.
3. Freeze writes briefly (maintenance banner), take a final delta copy, and flip the flag.
4. Keep Supabase read-only for at least one billing cycle.
5. Rollback: flip the flag back and reconcile any writes made through the API during the window. Because UUIDs are preserved, no client cache needs invalidation.

Never delete Supabase data as part of the cutover. Decommissioning is a separate, explicitly approved step.
