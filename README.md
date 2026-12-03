# APK Compiler

A Vercel-hosted Android build service. Users upload a ZIP containing a supported Android project and receive a debug APK, debug AAB, or both.

## Live service

- Android API: https://apk-compiler-ten.vercel.app/
- Repository: https://github.com/SDcompaniesug/APK-Compiler

## Architecture

- Vercel Node.js API handles authentication, upload signing, build authorization, status, and downloads.
- Neon Postgres stores accounts, sessions, build metadata, source archive references, and administrator roles.
- Private S3-compatible object storage retains original source ZIPs for the administrator archive.
- Each build runs in an isolated Vercel Sandbox microVM restored from the Android build snapshot.
- Compiled APK/AAB files are stored temporarily only while the device retrieves them. The Android client calls `POST /api/download-complete` after the local file is saved; the backend then deletes that temporary object.
- User deletion hides a build from that user's history but does not delete the administrator's source archive. An administrator can permanently delete the archive and record.

## Supported project types

- Native Android Java projects using Gradle.
- Native Android Kotlin projects using Gradle.
- Jetpack Compose projects using Kotlin and the Compose Gradle plugin.
- Flutter projects containing `pubspec.yaml` and an Android Gradle subproject.
- React Native projects containing `package.json` with `react-native` and an Android Gradle subproject. npm, Yarn, or pnpm dependencies are installed in the isolated runner.
- Android WebView projects packaged as Android Gradle projects. Their web assets are compiled into the app by the project's Android build.

The service detects Flutter and React Native automatically; ordinary Android Gradle projects use the Android Gradle build path. Release signing is not available unless a project supplies a supported signing configuration; debug outputs are the default.

## Android client workflow

1. The app authenticates with the existing account system.
2. It requests a private upload URL and uploads the ZIP directly to object storage.
3. It starts the build and polls status.
4. On completion, APK/AAB files are automatically downloaded to `/storage/emulated/0/App Compiler/`.
5. After each file is fully saved, the app acknowledges delivery so the temporary backend copy is deleted.
6. Build history retains metadata and the app icon, not the APK/AAB binary.

## API

- `POST /api/upload-url` — reserve a source archive and return a short-lived signed upload URL.
- `PUT uploadUrl` — upload ZIP bytes directly to private object storage.
- `POST /api/build` — start a build from the uploaded pathname; legacy multipart uploads are also archived.
- `GET /api/status?id=jobId` — get build state and available artifact metadata.
- `GET /api/builds` / `DELETE /api/builds?id=jobId` — user build history; deletion hides the row from the user but retains the admin archive.
- `GET /api/download?id=jobId&file=apk|aab` — stream a temporary compiled artifact.
- `POST /api/download-complete` — acknowledge a completed local download and delete the temporary compiled artifact.
- `GET /api/admin-builds` — administrator-only list containing app name, icon URL, and source availability.
- `GET /api/admin-source?id=jobId` — administrator-only source ZIP download.
- `GET /api/admin-icon?id=jobId` — administrator-only icon stream.
- `DELETE /api/admin-builds?id=jobId` — administrator-only permanent deletion of source ZIP, icon, record, and temporary output files.

## Required Vercel configuration

- `DATABASE_URL` — Neon Postgres connection.
- `AUTH_JWT_SECRET` — server-only HMAC key for account JWTs (at least 32 bytes).
- `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`, `AWS_ENDPOINT_URL_S3`, `AWS_REGION`, `AWS_BUCKET` — private S3-compatible object storage.
- `ANDROID_BUILD_SNAPSHOT_ID` — Vercel Sandbox snapshot containing Java 17, Android SDK/build tools, Gradle support, and Flutter where enabled.
- Vercel Sandbox OIDC access for the project.

No GitHub token or GitHub API credential is used by this compilation architecture.

## Database migration

Apply `database/migrations/2026-12-03-source-archive-admin.sql` before deploying the matching API version. It adds the admin role flag, source filename, and user-hidden build state.

To enable the admin account, set `public.app_users.is_admin = true` for the intended administrator account. Admin endpoints require a valid account session and this database role.

## Security and limits

- ZIP uploads are constrained to 50 MB; expanded contents are constrained to 500 MB.
- ZIP paths are validated before extraction.
- Builds run inside isolated Firecracker microVMs with network access for dependencies.
- Source ZIPs and icons remain private; admin downloads require administrator authorization.
- APK/AAB artifacts are temporary and are removed after download acknowledgement. They also carry a seven-day download expiry.
- User build deletion never removes the independent admin source archive.
- Treat uploaded Gradle scripts, npm lifecycle scripts, and project build logic as untrusted code.
