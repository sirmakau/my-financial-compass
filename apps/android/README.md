# Android client (Java + XML)

Native Android client for My Financial Compass. Authentication, the app shell, the live dashboard and the accounts screen are built against the Express API. M-Pesa capture is **SMS only** and forwards to the inbox webhook through WorkManager; notifications are not read. Native charts show cash flow and spending on the dashboard. Successful reads are saved in app-private storage, so screens show the last saved data when the phone has no network; the cache is cleared on sign-out and sign-in.

The visual reference is the **mobile** layout of the web app (`apps/web/src/components/AppLayout.tsx` and the pages). `docs/ANDROID_DESIGN_AUDIT.md` records the extracted tokens, the web-to-Android screen map and the remaining gaps.

## Requirements

- Android Studio (Ladybug or newer) or Gradle 8.9+
- JDK 17
- Android SDK 35 (compile/target), minimum device API 24

## Build

```bash
cd apps/android
gradle :app:assembleDebug -PMFC_API_BASE_URL=https://my-financial-compass.onrender.com
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Copy it to `apps/web/public/ledger.apk` to serve it from the Apps page.

To publish a new version:

1. Raise `versionCode` and `versionName` in `app/build.gradle`.
2. Build the APK with the command above.
3. Copy it to `apps/web/public/apk/ledger-<version>.apk` and to `apps/web/public/ledger.apk`.
4. Add a release entry at the top of `apps/web/src/content/apkReleases.ts` with the date, size, SHA-256, and notes.

Android Studio users can open the `apps/android` folder directly; the Gradle wrapper is not committed, so use the Studio-bundled Gradle or install Gradle locally.

## Structure

```text
app/src/main/
  AndroidManifest.xml
  java/com/financialcompass/MainActivity.java       shell and bottom navigation
  java/com/financialcompass/AuthActivity.java       sign in / create account
  java/com/financialcompass/DashboardFragment.java  live dashboard
  java/com/financialcompass/AccountsFragment.java   live accounts list + new account
  java/com/financialcompass/data/                   OkHttp client, auth + finance repositories,
                                                    encrypted token store
  java/com/financialcompass/MpesaSmsReceiver.java   SMS_RECEIVED capture, MPESA sender only
  java/com/financialcompass/MpesaSmsSync.java       catch-up inbox scan (first launch + every open)
  java/com/financialcompass/sms/PhoneSms.java       on-device SMS database import (latest 20 M-Pesa/Fuliza)
  java/com/financialcompass/SmsConsentActivity.java consent screen shown before the system prompt
  java/com/financialcompass/sms/MpesaSms.java       sender filter, code parsing, work naming (pure Java)
  java/com/financialcompass/sms/SmsQueue.java       WorkManager enqueue, unique per transaction code
  java/com/financialcompass/sms/MpesaSmsWorker.java webhook delivery, network constraint + backoff
  java/com/financialcompass/sms/LedgerKey.java      ledger-key resolution for background work
  app/src/test/java/com/financialcompass/sms/       JVM unit tests for the parsing rules
  java/com/financialcompass/model/                  API response models
  res/layout/activity_main.xml  shell: top bar, content, bottom navigation
  res/layout/fragment_dashboard.xml
  res/layout/fragment_accounts.xml
  res/layout/dialog_account_form.xml
  res/layout/item_bottom_nav.xml
  res/layout/item_dashboard_transaction.xml
  res/layout/item_account.xml
  res/layout/fragment_page.xml                       remaining placeholder destinations
  res/font/                    bundled Inter, Space Grotesk, JetBrains Mono
  res/mipmap-*/                launcher icons (legacy, round, adaptive foreground)
  res/mipmap-anydpi-v26/       adaptive icon definitions
  res/values/colors.xml        semantic palette (light)
  res/values/dimens.xml        spacing, radii, heights, type scale
  res/values/styles.xml        text appearances, cards, buttons, fields, pills
  res/values/themes.xml        Material 3 theme mapped onto the web tokens
  res/values/bools.xml         system-bar icon mode
  res/values-night/            dark palette + system-bar mode
  res/color/nav_item_tint.xml  selected/unselected nav tint
  res/drawable/                badge, pill, icon tile, surface and primary gradients
```

Reusable styles: `Widget.MyFinancialCompass.Card`, `.CardElevated`, `.CardOutlined`,
`.Button.Primary`, `.Button.Secondary`, `.Button.Ghost`, `.Button.Small`,
`.TextInputLayout`, `.TextInputEditText`, `.Badge`, `.Pill`, `.IconTile`.
Text appearances: `PageTitle`, `PageSubtitle`, `CardTitle`, `Eyebrow`, `Body`, `Meta`,
`FigureLarge`, `Figure`, `NavLabel`.

## Planned modules

```text
data/local        SQLite storage
data/remote       Retrofit/OkHttp API client
data/repository   Repositories
domain            Models and business rules mirroring the server
ui                Activities, fragments, adapters
sms               capture, filtering and WorkManager delivery
sync              catch-up scanning on app open
security          Keystore-backed credential storage
```

## Constraints

- Java only; no Kotlin, Jetpack Compose, React Native, Capacitor, Ionic, or WebView app shell.
- XML layouts with AndroidX and Material Components.
- All financial authority stays on the Express backend; the client parses nothing financial.
- SMS is the only M-Pesa capture source. Only messages from the `MPESA` sender are read, and the
  in-app consent screen is shown before the system permission prompt.
- Message text, phone numbers, balances and the ledger key are never logged.

## Status

The installable APK is `apps/web/public/ledger.apk` (`com.financialcompass`, built against the production API and served from the Apps page). It was installed and checked on a physical Android device.

Implemented: build configuration, manifest, launcher icon (legacy + adaptive, built from the
web logo), semantic light/dark palette, spacing and type scale, reusable card/button/field/pill
styles, Material 3 theme, bundled Inter / Space Grotesk / JetBrains Mono (Latin subset at the
weights the web app uses), app shell with the 56dp top bar and the scrollable six-destination
bottom navigation, sign-in/registration against `/api/v1/auth`, encrypted token storage, the
live dashboard (`/api/v1/dashboard/summary`) with loading/empty/error states, and the accounts
list with a new-account dialog (`GET`/`POST /api/v1/accounts`).

Not implemented: account deletion, interest accrual, category verification and balance reset
(the corresponding API modules do not exist yet); transactions, M-Pesa inbox/import, reports and
food screens; local storage, WorkManager and charts. Those destinations still render an explicit
"not connected" state instead of invented figures.

SMS and notification capture both forward to `/api/v1/sms-inbox/webhook` with the ledger key.
`MpesaNotificationListener` is unconnected until the user grants notification access in system
settings, and it reads only `com.safaricom.mpesa.app`, `com.android.stk` and `com.android.stk2`.
Neither capture path has been verified against a real M-Pesa app on a physical device, and a
transaction seen through both SMS and a notification can still be stored twice because the
server only deduplicates identical message text. No screen has been visually verified in an
emulator: this machine has the SDK and JDK but no emulator binary or system image.
