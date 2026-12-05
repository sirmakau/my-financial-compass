# Android design audit — web mobile as the reference

Phase 1 deliverable for replicating the web application's mobile design in the native
Android client. Everything below was read from the repository on 2026-12-05; nothing is
assumed.

## 1. Ground truth about the implementation target

The brief refers to "the existing Android APK codebase". That codebase is not present in
this repository, and neither is any APK under `apps/android`.

Facts:

- `apps/android` contains only: `settings.gradle`, `build.gradle`, `gradle.properties`,
  `app/build.gradle`, `AndroidManifest.xml`, one `MainActivity.java`, one
  `activity_main.xml` (title, tagline, status, version), `strings.xml`, `themes.xml`.
  There are no fragments, adapters, repositories, database, API client, services,
  WorkManager workers, SMS receivers, or notification listeners.
- No `.apk` or `.aab` exists anywhere under `apps/android`.
- The two APKs in the web workspace (`apps/web/public/ledger.apk` and
  `apps/web/src/assets/base.apk`, byte-identical, 8.7 MB) are **not** this application.
  Their manifest declares `com.app.soldjar.MainActivity`, `com.app.soldjar.SplashActivity`,
  `com.app.soldjar.MyApplication` and `com.app.soldjar.MyFirebaseMessagingService`, and the
  dex files carry Kotlin, Firebase Messaging, Google Mobile Ads and `androidx.webkit`
  WebView classes. There is no financial-compass package, no finance models, and no
  decompilable Java source that could serve as the migration target.

Consequence: the preservation requirements of the brief (existing Java business logic,
SQLite storage, offline queue, M-Pesa ingestion, notification monitoring, WorkManager jobs)
cannot be satisfied because none of that exists yet in this repo. This is a build-out of
the Android client, not a redesign of a working one. The web app is therefore the only
source of truth for both design and behaviour.

### Toolchain limitation

At audit time this machine had no JDK, Gradle, Android SDK or browser. A local toolchain was
later installed under `apps/android/.toolchain` (JDK 21, Gradle 8.11.1, Android SDK 35), so
the APK now builds. The toolchain still has **no emulator binary, system image or AVD**, and no
browser was added, so:

- The APK can be built here (`:app:assembleDebug`).
- No Android screenshots can be produced or compared here.
- No mobile-width screenshots of the web app can be produced here.

Visual parity therefore remains unverified. This audit is a code-level comparison only, and
says so rather than claiming parity.

## 2. What the web mobile layout actually is

Read from `apps/web/src/components/AppLayout.tsx`, `apps/web/src/index.css`,
`apps/web/tailwind.config.ts`, `apps/web/index.html`, `apps/web/src/App.tsx` and the pages.

### Shell

| Part | Web mobile implementation | Android implication |
| --- | --- | --- |
| Top bar | `sticky top-0 h-14` (56px), `border-b`, `bg-background/80 backdrop-blur`, 16px horizontal padding. Logo 28px + "Ledger" wordmark (Space Grotesk, semibold), then `BackendStatusPill` and an icon-only sign-out button | Custom `MaterialToolbar`-free header layout: 56dp, 16dp padding, logo + wordmark left, status pill + sign-out right; respects status bar inset |
| Sidebar | `hidden lg:flex`, 240px, fixed | Does not exist on phone; the desktop sidebar is never the reference |
| Bottom nav | `fixed inset-x-0 bottom-0`, `border-t`, `bg-background/95 backdrop-blur`, **horizontally scrollable** (`overflow-x-auto`), 7 items, each `min-w-[4.5rem]` (72px) with `flex-1`, icon 16px above a 10px label, 8px vertical padding | 7 destinations exceed Material's 5-item `BottomNavigationView`. To stay faithful, use a scrollable custom nav row (icon 16dp, label 10sp, min width 72dp, active tint primary) above the gesture/nav bar inset |
| Content spacer | `h-14` below the outlet | Bottom padding of 56dp + navigation-bar inset so the last card is never clipped |
| Page container | `px-4 py-6` (16px sides, 24px top/bottom), `max-w-7xl` (irrelevant at phone width) | 16dp horizontal, 24dp vertical |
| Page vertical rhythm | `space-y-6` (24px) | 24dp |
| Grid gaps | `gap-4` (16px); KPI cards collapse to 1 column below `md` | 16dp; single column on phones |

Nav items and order (must match exactly): Dashboard, Accounts, Transactions, Messages
(`/import`, with a pending-count badge), Reports, Food, Documentation. Active = `text-primary`,
inactive = `text-muted-foreground`; the badge is a primary pill with 12px count text.

There is no Settings route in the web app. Theme switching (`ThemeToggle`) and sign-out live
in the shell, so the brief's "Settings" screen maps to shell actions, not a screen. Landing
(`/`) and Apps (`/apps`) are marketing/APK-download pages and have no native counterpart.

### Design tokens (converted from the HSL variables in `index.css`)

Light theme:

| Token | HSL source | Hex |
| --- | --- | --- |
| background | 220 20% 98% | `#F9FAFB` |
| foreground | 222 47% 11% | `#0F1729` |
| card | 0 0% 100% | `#FFFFFF` |
| primary / accent / success / inflow | 158 64% 42% | `#27B07D` |
| secondary / muted | 220 14% 96% | `#F3F4F6` |
| muted-foreground | 220 9% 46% | `#6B7280` |
| border / input | 220 13% 91% | `#E5E7EB` |
| destructive | 0 84% 60% | `#EF4343` |
| warning | 38 92% 50% | `#F59F0A` |
| outflow | 0 72% 58% | `#E14747` |
| sidebar background | 0 0% 98% | `#FAFAFA` |
| sidebar accent | 240 4.8% 95.9% | `#F4F4F5` |

Dark theme:

| Token | HSL source | Hex |
| --- | --- | --- |
| background | 222 28% 7% | `#0D1017` |
| foreground | 210 20% 96% | `#F3F5F7` |
| card | 222 25% 10% | `#131720` |
| primary / inflow | 158 70% 48% | `#25D091` |
| secondary / muted | 222 20% 14% | `#1D212B` |
| muted-foreground | 220 12% 62% | `#929AAA` |
| border | 222 18% 18% | `#262B36` |
| destructive / outflow | 0 72% 58–62% | `#E45858` |
| warning | 38 92% 55% | `#F6A823` |
| sidebar background | 222 30% 6% | `#0B0D14` |
| sidebar accent | 222 20% 12% | `#181C25` |

Other tokens:

- Radius: `--radius: 0.625rem` → 10dp; `md` 8dp; `sm` 6dp. Buttons use 8dp, badges/pills
  are fully rounded, nav buttons are square.
- Shadows: card shadow `0 4px 20px -10px hsl(222 40% 40% / 0.25)` (dark: heavier), glow
  `0 0 40px -12px` primary at ~0.28 alpha. On Android these become low elevation (2–4dp)
  plus, for the net-worth card, the surface gradient; true coloured blur is not reproducible
  with elevation alone and is a known approximation.
- Gradients: primary `linear-gradient(135deg, #27B07D, hsl(180 64% 40%) ≈ #25A6A6)`;
  surface `linear-gradient(180deg, #FFFFFF, #F7F8FA)` (dark: `#171B24 → #0F1219`).
- Typography: Inter for UI, Space Grotesk for headings/branding (`font-display`), JetBrains
  Mono for all figures (`font-mono-figure`, tabular numerals). Headings use -0.02em tracking.

Type scale observed on mobile:

| Role | Web classes | Android |
| --- | --- | --- |
| Page title | `text-2xl font-semibold md:text-3xl` + display face | 24sp, semibold, display face |
| Page subtitle | `text-sm text-muted-foreground` | 14sp muted |
| Net worth figure | `text-4xl md:text-5xl` mono semibold | 36sp mono semibold |
| Card heading | `text-sm font-medium` + display face | 14sp medium display |
| KPI value | `text-xl` mono semibold | 20sp mono semibold |
| Body / list row | `text-sm` | 14sp |
| Meta (timestamps, hints) | `text-xs` (12px), `text-[10px]`/`text-[11px]` for nav and dense rows | 12sp / 10sp |
| Section eyebrow | `text-xs uppercase tracking-wider` | 12sp uppercase, letterSpacing 0.08 |
| Inputs / buttons | `h-10` (40px) inputs, `h-9` (36px) small buttons | 40dp / 36dp |

## 3. Screen map

Progress update (2026-12-05): authentication, the dashboard and the accounts screen are now
implemented natively and connected to the Express API; the other routes remain gaps. The
"Status" column below reflects the audit at Phase 1 except where noted in the update column.

| Web route | Web mobile content | Android target | Status |
| --- | --- | --- | --- |
| `/app` Dashboard | Page header + Quick add; net-worth card with 2×2 type tiles; M-Pesa available card with Fuliza progress; 3 KPI cards; cash-flow area chart with all/in/out/net toggle; spending donut with legend; recent transactions (8) | `fragment_dashboard.xml` + row layouts | Built: summary, M-Pesa and recent list. Charts and Quick add still missing |
| `/accounts` Accounts | Header actions (Verify categories, Reset balances, New account dialog); empty state; 1-column account cards with type icon tile, badge, balance, notes | `fragment_accounts.xml`, `dialog_account_form.xml`, `row_account.xml` | Built: header, New account dialog, empty/error/loading states, account cards. Verify categories / Reset balances / delete / accrual missing |
| `/transactions` Transactions | Search field + 3 filter selects in a card; table/list of rows with category select, direction colouring, edit/delete; pagination | `fragment_transactions.xml`, `item_transaction.xml` | Built: server-side search, account and direction filters, rows, loading/empty/error, pagination. Category filter, quick-add, edit/delete still missing (no API) |
| `/import` Messages & Import | Inbox card with select-all/bulk actions and per-message rows; manual paste card with account select and parse action; parsed batch review with editable fields and confirm | `fragment_inbox.xml`, `row_inbox_message.xml`, `row_parsed_transaction.xml` | Missing |
| `/reports` Reports | 4 summary cards; receivables aging table; AI insights card with generate button | `fragment_reports.xml`, `row_receivable.xml` | Missing |
| `/food` Food Advisor | Budget/slot selector, combo list, category grid, purchase confirm dialog with account select | `fragment_food.xml`, `dialog_combo.xml` | Missing |
| `/auth` Auth | Centred logo lockup, sign-in/create-account tabs, email + password fields, primary submit, privacy note, docs link | `activity_auth.xml` | Built: tabs, fields, submit, privacy note. Docs link missing |
| `/Documentation` Documentation | Long-form documentation and diagrams | Native screen only if it can be generated from the same content; otherwise open the web docs | Deferred, justified |
| `/` Landing, `/apps` | Marketing and APK download | No native screen (not part of the app) | Not applicable |

Shared components that must be built once and reused: page header (title, subtitle, trailing
action), card (surface, 1dp border, 10dp radius, 16/24dp padding), stat tile, status pill,
badge, primary/secondary/ghost buttons, text input with label, select/dropdown, empty state,
loading spinner, error banner, bottom nav, top bar, list row with leading icon and trailing
figure.

## 4. Differences between web mobile and the current Android scaffold

| Area | Web mobile | Android today |
| --- | --- | --- |
| Navigation | Sticky 56px top bar + 7-item scrollable bottom nav, active tint | None; single static activity |
| Colour system | 20+ semantic tokens, light and dark | Only the default Material3 scheme |
| Typography | Inter / Space Grotesk / JetBrains Mono, defined scale | Material default type scale |
| Cards | White/near-black surface, 1dp border, 10dp radius, subtle shadow | None |
| States | Loading spinners, empty states, error copy, toasts | None (placeholder copy only) |
| Data | Supabase via TanStack Query hooks with persisted cache and offline outbox | None |
| Screens | 11 routes | 1 placeholder screen |
| Theming | Explicit system/light/dark preference stored on device | `DayNight` theme only, no persistence |

## 5. Blockers that shape the implementation order

1. **No Android data layer.** The brief's "connect every screen to the existing Java
   repositories" has no referent. A repository/API layer has to exist first, or screens can
   only render empty/loading states — which would be a mock, explicitly forbidden.
2. **No stable API to target.** The web app still reads Supabase directly; the Express +
   Neon backend is at Phase 1 (scaffold, `/health`, no auth or finance endpoints). Building
   an Android client against Supabase would contradict the migration direction, and building
   it against `/api/v1` endpoints that do not exist yet would be fabricated integration.
3. **No build verification.** Layout and Java changes here cannot be compiled, so they must
   be treated as unverified until built with JDK 17 + SDK 35.

The defensible sequence is therefore: design tokens and reusable components (buildable
without data), then the API contract and data layer once Express exposes finance endpoints,
then screens wired to real data, then visual verification on a device.

## 6. Deliverables produced in this phase

- `docs/ANDROID_DESIGN_AUDIT.md` (this document).
- `apps/android/app/src/main/res/values/colors.xml` and `values-night/colors.xml` — the
  semantic palette above.
- `apps/android/app/src/main/res/values/dimens.xml` — spacing, radii, heights, type sizes.
- `apps/android/app/src/main/res/values/styles.xml` — text appearances, card, button,
  input, badge, nav item, status pill.
- `apps/android/app/src/main/res/values/themes.xml` — Material3 DayNight theme mapped onto
  the web tokens, with matching status/navigation bar treatment.
- `apps/android/app/src/main/res/color/nav_item_tint.xml` — selected/unselected nav tint.
- `apps/android/app/src/main/res/font/` — Inter, Space Grotesk and JetBrains Mono, instanced
  and subset.
- Launcher icon: legacy/round `mipmap-*` PNGs and adaptive icon in `mipmap-anydpi-v26`,
  built from the web logo (green plate `#02904F`, white pulse foreground).
- App shell: `MainActivity` + `activity_main.xml` + `item_bottom_nav.xml`, and
  `PageFragment` + `fragment_page.xml` for the seven destinations.

## 7. Known limitations

- Visual parity is **not** verified: the APK builds, but no emulator/system image is installed
  and no screenshots were compared.
- Card shadows are approximated with elevation; the web's coloured bloom and gradient
  borders cannot be reproduced exactly in XML.
- Fonts are bundled: Inter, Space Grotesk and JetBrains Mono were instanced from the
  upstream variable fonts at the weights the web uses (400/500/600), subset to Latin and
  placed in `res/font`. They still need a build/device check, which this machine cannot do.
- Charts (area and donut) have no native implementation yet; they need a custom `View` or a
  chart library decision. No chart dependency has been added.
- The seven-item bottom nav is hand-rolled rather than a `BottomNavigationView`, because
  Material's component caps destinations at five.
