# APK Compiler Android 1.2.2

Changes based on the authenticated v1.2.1 source project:

- Active build rows now offer **Cancel build**. The confirmation uses the authenticated delete endpoint; the existing backend stops the associated sandbox before removing the build record and artifacts.
- Deleting an active build from the Builds page also stops the server-side sandbox and stops its local polling loop.
- Home page Recent builds shows completed builds only and is hidden when there are no completed builds.
- Reduced the Settings page's bottom padding and footer spacing.
- Renamed Admin credits to Developer credits.
- Added a build-started in-app/system notification and vibration feedback for build-started, build-result, and crash notifications.
- Crash reports remain in the `App Compiler/crash logs` folder (with app-private fallback); the crash notification points to the folder instead of displaying the stack trace in the app.
- Updated displayed app version to 1.2.2.

## Security follow-up

The login API already validates access/refresh tokens on the server. Preventing a repackaged/modded client from obtaining a new session requires server-verified app attestation (recommended: Google Play Integrity) and the production signing certificate allowlist. This is not something a client-side check or a hard-coded app secret can secure. The attestation enforcement is not enabled in this Android-only update; it needs the Play Integrity Cloud project number, the production signing certificate SHA-256 digest, and server-side verification credentials/configuration before it can be safely enforced without locking out the legitimate app.
\n\n# APK Compiler 1.2.3\n\n- Completed builds now automatically enqueue downloads for their available APK/AAB artifacts.\n- Downloads continue using the existing authenticated backend endpoint and save to `/storage/emulated/0/App Compiler/`.\n- Unique WorkManager jobs prevent duplicate automatic downloads; an existing non-empty local artifact is not downloaded again.\n- Release builds now enable R8 optimization and resource shrinking.\n\nNote: this Android client archive does not include the Vercel backend or a separate admin application. Admin source-ZIP archive listing, download and deletion require corresponding backend endpoints and the admin app source.\n