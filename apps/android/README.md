# Android client (Java + XML)

Native Android client for My Financial Compass. Build configuration, manifest, launcher activity, the design system and the launcher screen are in place; finance screens, API client, local database, sync, and notification monitoring do not exist yet.

The visual reference is the **mobile** layout of the web app (`apps/web/src/components/AppLayout.tsx` and the pages). `docs/ANDROID_DESIGN_AUDIT.md` records the extracted tokens, the web-to-Android screen map and the remaining gaps.

## Requirements

- Android Studio (Ladybug or newer) or Gradle 8.9+
- JDK 17
- Android SDK 35 (compile/target), minimum device API 24

## Build

```bash
cd apps/android
gradle :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Android Studio users can open the `apps/android` folder directly; the Gradle wrapper is not committed, so use the Studio-bundled Gradle or install Gradle locally.

## Structure

```text
app/src/main/
  AndroidManifest.xml
  java/com/financialcompass/MainActivity.java
  res/layout/activity_main.xml  shell: top bar, content, bottom navigation
  res/layout/item_bottom_nav.xml
  res/layout/fragment_page.xml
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
sms               SMS import
notifications     MpesaNotificationListener and filtering
sync              WorkManager queue
security          Keystore-backed credential storage
```

## Constraints

- Java only; no Kotlin, Jetpack Compose, React Native, Capacitor, Ionic, or WebView app shell.
- XML layouts with AndroidX and Material Components.
- All financial authority stays on the Express backend.
- Notification monitoring requires explicit user consent and only reads the selected M-Pesa packages.

## Status

Not built or installed on a device yet, and this repository contains no APK for the app.
The two `.apk` files under `apps/web` are an unrelated Kotlin application
(`com.app.soldjar`), so they are not the implementation target.

Implemented: build configuration, manifest, launcher icon (legacy + adaptive, built from the
web logo), semantic light/dark palette, spacing and type scale, reusable card/button/field/pill
styles, Material 3 theme, bundled Inter / Space Grotesk / JetBrains Mono (Latin subset at the
weights the web app uses), app shell with the 56dp top bar and the scrollable seven-destination
bottom navigation, and seven page destinations with their page headers.

Not implemented: finance screen bodies, API client, local storage, sync, WorkManager,
SMS/notification monitoring, charts, authentication. Each destination currently renders an
explicit "not connected" state instead of invented figures. Notification monitoring cannot be
claimed to work until it is verified against a real M-Pesa app on a physical device.
