# Android client (Java + XML)

Native Android client for My Financial Compass. This is a scaffold: build configuration, manifest, launcher activity, and theme are in place, but no finance screens, API client, local database, sync, or notification monitoring exist yet.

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
  res/layout/activity_main.xml
  res/values/strings.xml
  res/values/themes.xml
```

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

Not built or installed on a device yet. Notification monitoring cannot be claimed to work until it is verified against a real M-Pesa app on a physical device.
