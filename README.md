# TikLog Android — 0.1.0-alpha

Unofficial Android messaging-client prototype, not affiliated with TikTok or Vencord. Hosts the genuine TikTok web messaging page with an opt-in, encrypted local archive. Live TikTok integration is unverified.

## Build

Open Actions → Build TikLog APK. The push to main should trigger a build; manual workflow dispatch is also configured. Download the TikLog-debug artifact from a successful run and extract app-debug.apk. Android 8.0+ is required. Debug signing keys may vary across runs; uninstalling the app deletes the archive.

Local build: JDK 17, Gradle 8.9, Android SDK platform 35 and build-tools 35.0.0. Run gradle :app:assembleDebug. Run node --test tests/capture.test.cjs for synthetic adapter tests.

## Usage and limitations

Use your own account and a consenting test conversation. Sign in using TikTok's own web interface, open a chat, and explicitly enable capture with your unique account label. Stop capture before switching accounts. The app reads supported visible text in the foreground, using hypothetical DOM selectors; if the adapter is not matched, no capture is possible. It records local observation timestamps, not confirmed send timestamps. An explicit recall marker is recorded only for a previously archived message; disappearing rows are not treated as deletions. No recovery of messages missed before capture. Hidden and explicitly ephemeral rows are excluded. No background logging, private API, credential extraction, authentication bypass, media archiving, or cloud sync.

The local archive uses Android Keystore AES-256-GCM, with a 2,000-event / 8 MiB limit. No independent archive PIN yet. Clear the archive and web session separately in settings. Respect other participants' privacy and platform terms. Login, live capture, recall handling, and Android runtime behavior require device testing. Seven synthetic adapter tests passed locally before upload, but they do not prove live compatibility.
