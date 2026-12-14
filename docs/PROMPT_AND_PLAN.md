# Messages — Master Prompt & Implementation Plan

## Saved Prompt Summary
Build **Messages**, a complete, production-ready native Android SMS client inspired by Google Messages using Kotlin, Jetpack Compose, Material 3, Clean Architecture + MVVM, Room, DataStore Preferences, and native Android Telephony/SMS APIs.

Core Capabilities:
- Real SMS Inbox (ContentProvider + ContentObserver reactive updates, pagination, dual-SIM badges, unknown sender handling)
- Real SMS Sending (`SmsManager` single & multipart, dual-SIM selection, sent/delivered tracking, retry & error handling)
- Modern Conversation UI (incoming/outgoing bubbles, date separators, scroll-to-latest, search, copy, delete, share, multi-select, message details)
- Default SMS Role Integration (`RoleManager` on Android 10+ / `Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT` on Android 8-9, `SMS_DELIVER`, `SMS_RECEIVED`, `WAP_PUSH_DELIVER`, `RESPOND_VIA_MESSAGE`)
- Advanced Features: Contacts Integration, Local OTP Detection & Copy (zero logging/upload), Local Spam Filtering & Blocked Numbers, Archive/Restore, Scheduled SMS (`AlarmManager` + reboot rescheduling), Unified Search, Notifications (grouping, direct reply, mark-as-read, delete, privacy modes), Local Backup & Restore (SAF JSON export/import with optional AES-GCM passphrase encryption)
- Offline-First Privacy (no internet permission, no cloud upload, no OTP logging)
- Release Optimization (R8 minification, resource shrinking, unused dependencies removed)

---

## Phased Implementation Plan

### Phase 1: Project Configuration, Branding, and Core Architecture
- Keep `namespace = "com.example"` for build stability, set app name `Messages`, sync `metadata.json`.
- Optimize `app/build.gradle.kts` (enable `navigation-compose`, `datastore-preferences`, Room + KSP; comment out unused Firebase/Retrofit/Moshi/OkHttp libraries; enable R8 + shrinkResources in release).
- Generate adaptive launcher icon + onboarding/empty-state illustrations + bundle Google Fonts (`Plus Jakarta Sans`, `Inter`, `JetBrains Mono`).
- Organize clean packages under `com.messages.app`: `core/`, `data/`, `domain/`, `presentation/`, `receiver/`, `service/`, `di/`.

### Phase 2: Domain Models & Pure-Kotlin Engines
- Domain models: `SmsMessage`, `Conversation`, `ContactInfo`, `SimInfo`, `ScheduledSms`, `BlockedNumber`, `SpamRule`, `BackupPayload`, `ThemeConfig`, `AppPreferences`.
- Pure engines: `PhoneNumberNormalizer`, `OtpDetector`, `SpamDetector`, `SmsBackupCrypto` (PBKDF2 + AES-GCM), `SmsBackupSerializer`.

### Phase 3: Data Layer (Room, DataStore, SMS ContentProvider, Contacts, Dual-SIM)
- `MessagesDatabase` with DAOs for `ConversationStateEntity`, `BlockedNumberEntity`, `SpamRuleEntity`, `ScheduledSmsEntity`, `MessageStatusOverlayEntity`.
- `UserPreferencesRepository` backed by Jetpack DataStore Preferences.
- `SystemSmsDataSource` wrapping `Telephony.Sms` & `MmsSms` `ContentResolver` with `ContentObserver` `callbackFlow`, paginated loading, insert/update/delete, thread read-marking.
- `ContactsDataSource` wrapping `ContactsContract` lookup + in-memory avatar cache.
- `SimInfoProvider` wrapping `SubscriptionManager` + `SmsManager` selection across Android 8–16.

### Phase 4: System Receivers, Headless Service, Notifications, and Scheduler
- `AndroidManifest.xml` declarations (`SMS_DELIVER`, `SMS_RECEIVED`, `WAP_PUSH_DELIVER`, `SEND_RESPOND_VIA_MESSAGE`, `SEND`/`SENDTO` schemes, `BOOT_COMPLETED`, runtime permissions).
- `SmsReceiver`, `MmsReceiver`, `SmsStatusReceiver`, `NotificationActionReceiver`, `ScheduledSmsReceiver`, `BootCompletedReceiver`, `HeadlessSmsSendService`.
- `SmsNotificationHelper` with Android 8+ channels, privacy modes (`FULL`, `SENDER_ONLY`, `HIDDEN_CONTENT`), direct reply `RemoteInput`, Mark Read, Copy OTP, and Delete actions.
- `ScheduledSmsScheduler` using `AlarmManager` with exact-alarm fallback and reboot rescheduling.

### Phase 5: Material 3 Theme, Navigation & Screens
- Adaptive `MessagesTheme` supporting System/Light/Dark, Material You Dynamic Color, and 5 curated accent palettes.
- Type-safe Compose Navigation with Inbox 3-dot menu Settings entry (housing Archived, Scheduled SMS, Spam & Blocked, Theme, Notifications, SIM, Backup & Restore, About) and rotating RGB Start Chat FAB.

### Phase 6: Testing, Optimization, and Build Verification
- Unit tests (`CoreEnginesUnitTest`).
- Robolectric integration & Compose UI tests (`MessagesRobolectricTest`, `ExampleRobolectricTest`).
- `README.md` with setup, APK build instructions, and honest platform limitations.
- Full compilation (`compile_applet`) and test suite execution (`./gradlew :app:testDebugUnitTest`).
