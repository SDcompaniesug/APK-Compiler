# APK Compiler (com.appstudio.app) — Jetpack Compose

Version: 1.2.3

Compose port of the "App Compiler" web UI, merged with the features of APKCompilerAndroid.

* Home: pick ZIP -> upload (progress) -> build -> live status polling -> automatic APK/AAB download to `/storage/emulated/0/App Compiler/`; recent builds show app icon + name.
* Builds: app icon/name, file size, APK/AAB, Install (after download), Download (WorkManager, pause/resume/cancel
  notification actions), long-press to delete, refresh icon in the top bar.
* Settings: Build notifications toggle + About items (About app, Admin credits, Terms, Privacy).
* Storage: downloads go to /storage/emulated/0/App Compiler (all-files access on Android 11+, runtime permission below).
* Notifications: Android notifications for build completion/failure and download progress/completion.

Backend: `BASE_URL` in app/build.gradle.kts (default https://apk-compiler-ten.vercel.app).
Build: open in Android Studio (JDK 17) or run `./gradlew assembleDebug`.
Optional: add Manrope TTFs to res/font and swap `AppFont` in ui/Theme.kt.

## Added
* Splash screen on every launch; 3 skippable how-to screens on first install (then storage + notification permission requests).
* "Download finished" and build completed/failed notifications (alerts channel); tapping them opens the Builds page.
* Crash reporter: writes /storage/emulated/0/App Compiler/crash logs/crash-<time>.txt (falls back to the app's external
  folder if storage access is not granted) and posts a notification; tapping it opens the log file.
* About items and info pages use theme-coloured vector icons.

## Authentication
* Sign in / create account screen; JWT access + refresh tokens stored encrypted on the device (`Auth.kt`).
* Every API call sends `Authorization: Bearer <token>`, refreshes automatically, and signs the user out when the server ends the session.
* Account + Sign out in Settings.
* The server side lives in `backend/` – deploy it and protect all endpoints (see `backend/README.md`). Without it the app cannot sign in.


## Account authentication (v1.2.1)

The Android client requires a server-verified account session before opening compiler features. On startup, a saved refresh token is exchanged with `POST /api/auth/refresh`; the app remains locked until the backend accepts it. Tokens are stored only with Android EncryptedSharedPreferences (there is no plaintext fallback).

The backend must deploy `api/auth/register`, `api/auth/login`, `api/auth/refresh`, `api/auth/logout`, and `api/auth/me`. Set the server-only `AUTH_JWT_SECRET` environment variable to a cryptographically random value of at least 32 bytes. Never put this secret in the Android app. The database migration in `database/migrations/2026-11-16-account-auth.sql` creates account/session tables and adds build ownership. All compiler endpoints require a signed access JWT and enforce ownership of build jobs and artifacts.


## Version 1.2.3 updates

- Completed builds automatically queue downloads for every available APK/AAB artifact.
- Downloads use unique WorkManager jobs to avoid duplicate transfers and skip files already present locally.
- Manual downloads use the same scheduler.
- Release builds enable R8 optimization and resource shrinking.

## Backend and admin scope

This ZIP contains the Android client only. It does not include the Vercel backend or the separate admin application. The existing client API still expects the backend's authenticated build and artifact-download endpoints. Retaining uploaded source ZIPs for admin download/deletion while avoiding permanent APK/AAB storage requires backend-side storage and endpoint changes, plus corresponding admin-app implementation.
