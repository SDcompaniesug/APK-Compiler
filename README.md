# APK Compiler

An Android build service with a Vercel API and GitHub Actions build workers. Users upload a ZIP containing a supported Android project and receive a debug APK, debug AAB, or both.

## Architecture

- Vercel Node.js API handles account authentication, upload signing, build authorization, status, and downloads.
- Neon Postgres stores accounts, sessions, build metadata, source archive references, and administrator roles.
- Private S3-compatible object storage retains original source ZIPs for the administrator archive and temporary APK/AAB outputs.
- **GitHub Actions performs all Android compilation** on an Ubuntu runner with Java 17 and Android SDK. Flutter and Node are provisioned when required.
- The API dispatches a `repository_dispatch` event to this repository. The workflow retrieves short-lived, signed source/output URLs from authenticated runner endpoints; source URLs and storage credentials are never placed in the dispatch payload.
- The workflow uploads finished artifacts directly to private object storage, then reports success/failure to the API through a shared-secret-protected callback.
- The Android client polls the existing `/api/status` endpoint and downloads artifacts through the existing authenticated `/api/download` endpoint.
- User deletion hides a build from that user's history but does not delete the administrator's source archive.

## Required configuration

### Vercel environment variables

Keep the existing account/database/object-storage variables:

- `DATABASE_URL` — Neon Postgres connection.
- `AUTH_JWT_SECRET` — server-only HMAC key for account JWTs (at least 32 bytes).
- `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`, `AWS_ENDPOINT_URL_S3`, `AWS_REGION`, `AWS_BUCKET` — private S3-compatible object storage.

Add:

- `GITHUB_ACTIONS_TOKEN` — fine-grained GitHub token with **Actions: read/write** and **Contents: read/write** on this repository. It is used only by the backend to dispatch a workflow.
- `GITHUB_ACTIONS_REPOSITORY` — `SDcompaniesug/APK-Compiler`.
- `RUNNER_SHARED_SECRET` — long random secret used to authenticate workflow callbacks. Use the same value in the GitHub Actions repository secret.

### GitHub Actions repository secrets

Configure these in **Settings → Secrets and variables → Actions → New repository secret**:

- `COMPILER_API_BASE_URL` — the deployed Vercel API origin, e.g. `https://apk-compiler-ten.vercel.app` (no trailing slash).
- `RUNNER_SHARED_SECRET` — exactly the same random secret configured in Vercel.

No AWS credentials or GitHub token are needed in the workflow. The backend returns short-lived, single-purpose signed URLs after authenticating the runner.

### GitHub Actions

Enable Actions for the repository. The workflow is `.github/workflows/android-build.yml`; it accepts backend `repository_dispatch` events and manual `workflow_dispatch` runs. The repository must have Actions enabled and the default branch must contain the workflow before the backend can dispatch builds.

## Supported project types

- Native Android Java projects using Gradle.
- Native Android Kotlin projects using Gradle.
- Jetpack Compose projects using Kotlin and the Compose Gradle plugin.
- Flutter projects containing `pubspec.yaml` and an Android Gradle subproject.
- React Native projects containing `package.json` with `react-native` and an Android Gradle subproject.
- Android WebView projects packaged as Android Gradle projects.

The service detects Flutter and React Native automatically; ordinary Android Gradle projects use the Android Gradle build path. Debug outputs are the default. Release outputs require a valid signing configuration supplied by the project.

## Android client workflow

1. The app authenticates with the existing account system.
2. It requests a private upload URL and uploads the ZIP directly to object storage.
3. It starts the build; the API dispatches a GitHub Actions workflow.
4. The app polls `GET /api/status?id=jobId`.
5. On completion, APK/AAB files are downloaded to `/storage/emulated/0/App Compiler/`.
6. After each file is fully saved, the app acknowledges delivery so the temporary backend copy is deleted.
7. Build history retains metadata, not APK/AAB binaries. Original source ZIPs remain available to administrators.

## API

- `POST /api/upload-url` — reserve a source archive and return a short-lived signed upload URL.
- `PUT uploadUrl` — upload ZIP bytes directly to private object storage.
- `POST /api/build` — start a build from the uploaded pathname; legacy multipart uploads are also archived.
- `GET /api/status?id=jobId` — get build state and available artifact metadata.
- `GET /api/builds` / `DELETE /api/builds?id=jobId` — user build history; deletion hides the row from the user but retains the admin archive.
- `GET /api/download?id=jobId&file=apk|aab` — stream a temporary compiled artifact.
- `POST /api/download-complete` — acknowledge a completed local download and delete the temporary compiled artifact.
- `GET /api/runner-job?id=jobId` — authenticated GitHub Actions worker endpoint; returns signed source and output URLs.
- `POST /api/runner-result` — authenticated worker callback for build completion/failure.
- `GET /api/admin/builds`, `GET /api/admin/source?id=jobId`, `GET /api/admin/icon?id=jobId`, `DELETE /api/admin/builds?id=jobId` — administrator archive operations.

## Database migration

Apply `database/migrations/2026-12-03-source-archive-admin.sql` before deploying the matching API version. It adds the admin role flag, source filename, and user-hidden build state.

To enable the admin account, set `public.app_users.is_admin = true` for the intended administrator account. Admin endpoints require a valid account session and this database role.

## Security and limits

- ZIP uploads are constrained to 50 MB; expanded contents are constrained to 500 MB.
- ZIP paths are validated before extraction.
- Build workers run in isolated GitHub-hosted runners; treat uploaded Gradle scripts, npm lifecycle scripts, and project build logic as untrusted code.
- Source ZIPs and icons remain private; admin downloads require administrator authorization.
- APK/AAB artifacts are temporary and are removed after download acknowledgement. They also carry a seven-day download expiry.
- User build deletion never removes the independent admin source archive.
- Do not expose `GITHUB_ACTIONS_TOKEN` or `RUNNER_SHARED_SECRET` in the Android app or public frontend.
