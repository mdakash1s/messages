# Messages

A privacy-first, offline-native Android SMS application built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Clean Architecture + MVVM**, **Room**, **DataStore Preferences**, and native **Android Telephony / SmsManager / RoleManager** APIs.

## Features

- **Real Device SMS Inbox & Sending**: Reads directly from Android's authoritative `Telephony.Sms` ContentProvider with a `ContentObserver` reactive stream. Sends single and multipart SMS via `SmsManager` with `SENT` / `DELIVERED` tracking, retry on failure, airplane-mode & SIM readiness checks.
- **Dual-SIM Support**: Queries `SubscriptionManager` for active SIM 1 / SIM 2 slots, lets you filter the inbox by SIM, switch SIMs directly inside the chat composer, and configure a default SIM in Settings.
- **Default SMS App Role Flow**: Complete `RoleManager` (Android 10+) and `ACTION_CHANGE_DEFAULT` (Android 8–9) integration with `SMS_DELIVER`, `SMS_RECEIVED`, `WAP_PUSH_DELIVER`, `RESPOND_VIA_MESSAGE`, and `sms:` / `smsto:` intent filters.
- **On-Device OTP Detection**: Extracts 4–8 digit verification codes locally in memory with a 1-tap **Copy OTP** chip in conversations, inbox previews, and notifications (`EXTRA_IS_SENSITIVE` clipboard flag on Android 13+). Never logged or uploaded.
- **Local Spam Filtering & Blocked Numbers**: Block senders, define custom keyword or regex rules (matching sender and/or message body), and inspect flagged spam threads.
- **Scheduled SMS**: Schedule messages with Material 3 Date & Time Pickers backed by Room persistence, `AlarmManager`, and `BOOT_COMPLETED` rescheduling.
- **Notifications**: Grouped Android 8+ notification channels, Direct Reply (`RemoteInput`), Mark as Read, Copy OTP, Delete, and 3 privacy levels (`Full`, `Sender Only`, `Hidden Content`).
- **Local Backup & Restore**: Storage Access Framework (SAF) JSON export/import with optional PBKDF2 + AES-256-GCM passphrase encryption. No cloud dependency and no `INTERNET` permission.
- **Material 3 Screens & Custom Theme**: System/Light/Dark modes, Material You Dynamic Color, 5 curated accent palettes, and easy access to Archived, Scheduled SMS, Spam & Blocked, and Settings from the 3-dot overflow menu.

## Project Structure

- `app/src/main/java/com/example/MainActivity.kt` — Entry point (`enableEdgeToEdge`, intent routing)
- `app/src/main/java/com/messages/app/core/` — `common/` (OTP, Spam, Normalizer, Segmenter, Backup Crypto), `navigation/`, `permissions/`, `ui/` (Theme & shared components)
- `app/src/main/java/com/messages/app/data/` — `database/` (Room entities/DAOs), `sms/` (SystemSmsDataSource, SimInfoProvider, Scheduler), `contacts/`, `repository/`
- `app/src/main/java/com/messages/app/domain/` — `model/`, `repository/`
- `app/src/main/java/com/messages/app/presentation/` — Compose screens + ViewModels
- `app/src/main/java/com/messages/app/receiver/` & `service/` — BroadcastReceivers and `HeadlessSmsSendService`

## Building & Testing

```bash
# Run unit & Robolectric UI/integration tests
./gradlew :app:testDebugUnitTest

# Build debug APK
./gradlew :app:assembleDebug

# Build minified & resource-shrunk release APK (requires signing env vars)
./gradlew :app:assembleRelease
```

The **Android Debug APK** GitHub Actions workflow (`.github/workflows/android-debug.yml`) runs unit tests, decodes `debug.keystore.base64`, and builds `messages-debug-apk` on pushes, pull requests, or manual runs.

The **Android Release APK** workflow (`.github/workflows/android-release.yml`) builds a minified, resource-shrunk signed release APK (`.apk`) and App Bundle (`.aab`) on `v*` tags or manual dispatch when `RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` (key alias `upload`) are configured in **Settings → Secrets and variables → Actions**.

## Honest Platform Limitations

- **Default SMS Role**: On Android 4.4+, only the active Default SMS App can write incoming `SMS_DELIVER` rows, mark system SMS threads as read, delete system SMS messages, or restore SMS backups into the system provider.
- **MMS / RCS**: This build focuses on SMS; a compliant `WAP_PUSH_DELIVER` receiver is registered to satisfy Android's Default SMS App eligibility requirements, while MMS media rendering and carrier RCS are outside scope.
- **Spam Detection**: Filtering uses local blocked lists, custom rules, and on-device heuristics rather than carrier-level network spam databases.
- **Exact Scheduled Alarms**: On Android 12+, if the user does not grant `SCHEDULE_EXACT_ALARM`, `AlarmManager` falls back to `setAndAllowWhileIdle`, which the OS may batch slightly for battery optimization.
