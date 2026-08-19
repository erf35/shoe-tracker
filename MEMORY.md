# Project Memory

## Project: NFC Shoe Mileage Tracker
An Android app (Kotlin, API 34, Jetpack Compose, Jetpack Glance) to track mileage and steps of shoes using NFC tags, Health Connect, and Google Drive (App Data folder).

### Architecture & Components
- **NFC (`NfcManager.kt`):**
  - Uses Foreground Dispatch with filters for NDEF (`text/plain`), Tag, and Tech discovery.
  - Formats and writes text records (`TNF_WELL_KNOWN`, `RTD_TEXT`) containing UUIDs.
  - Decodes NDEF status bytes using standard `0x3F` language code mask with bounds checking.
  - Safe connection lifecycle handling (always closing tags in `finally` blocks).
  - Uses `IntentCompat.getParcelableExtra`.
- **Health Connect (`HealthConnectManager.kt`):**
  - Checks SDK availability (`HealthConnectClient.getSdkStatus`).
  - Queries `StepsRecord.COUNT_TOTAL` via `AggregateRequest` over valid time ranges.
- **Notifications (`TrackingNotificationManager.kt`):**
  - Notification channel `active_shoe_channel` (`IMPORTANCE_LOW`).
  - Shows persistent status bar notification when a shoe is tracking (`isActive == true`) and notification setting is enabled.
  - Automatically cleared on stop or notification toggle off.
- **Storage & Sync (`LocalDataManager.kt`, `DriveManager.kt`):**
  - Local `SharedPreferences` JSON cache as primary source of truth.
  - Seamless offline mode with dirty-flag tracking (`hasUnsyncedChanges`).
  - Google Drive REST API v3 (App Data folder `shoes_ledger.json`, filtering out trashed files).
  - CSV Export via Android Storage Access Framework (`ActivityResultContracts.CreateDocument`).
  - One-tap Data Reset / Wipe (`clearAllLocalData()` + `clearShoesLedger()`) with red alert confirmation dialog.
- **Settings & Goals (`SettingsManager.kt`, `ShoeRecord.kt`):**
  - Separate `SharedPreferences` file (`shoe_tracker_settings`) for app settings.
  - Reactive `StateFlow` properties: `distanceUnit` (km/mi), `darkMode` (system/light/dark), `autoSync` (Boolean), `showActiveShoeNotification` (Boolean), `defaultStepGoal` (Long), `enableStepTracking` (Boolean).
  - `stepGoal` / Life Span target property per shoe (`ShoeRecord.kt`, default 10,000 steps).
  - Optional step tracking: when disabled, app focuses purely on distance tracking.
  - Distance stored in km internally; converted at display/export time via `convertDistance()`.
- **Auth (`AuthManager.kt`):**
  - Silent sign-in with interactive fallback requesting `DRIVE_APPDATA` OAuth scope.
  - Exposes `getSignedInEmail()` and `signOut()` for Google Account info & sign-out in settings.
- **State & Tracking Logic (`ShoeViewModel.kt`):**
  - Single active shoe enforcement: starting any shoe automatically stops any currently active shoe and calculates its steps to prevent double-counting.
  - Auto-updates Home Screen Widget (`ShoeWidget().updateAll`) and persistent active tracking notification on every mutation.
  - Re-syncs local ledger on `MainActivity.onResume()` to capture widget toggles.
  - Exposes `settingsManager` and `signedInEmail` for UI observation.
- **Home Screen Widget (`ShoeWidget.kt`, `ToggleShoeAction.kt`):**
  - Built with Jetpack Glance with explicit color providers for light/dark theme contrast.
  - One-tap start/stop toggling directly from the home screen with auto-stop for previous shoes.
- **UI Screens (`SyncScreen.kt`, `AddShoeScreen.kt`, `SettingsScreen.kt`):**
  - Drag-and-drop reorderable shoe list.
  - Shoe cards feature optional Life Span progress ring (`CircularProgressIndicator`) showing step completion percentage.
  - Edit shoe dialog allows customizing Life Span target per shoe alongside name, total steps, and distance.
  - Settings gear icon in header navigates to SettingsScreen.
  - SettingsScreen sections: Google Account Info (signed-in email, Sign-Out / Sign-In), Tracking & Lifespan (Enable Step Tracking toggle, Show Active Shoe Notification toggle, Default Shoe Lifespan target), Data (Export CSV, Distance Unit km/mi, Data Reset / Wipe with confirmation), Appearance (Theme: System/Light/Dark), Sync (Auto-sync toggle), About (version).
  - Direct creation with or without NFC, plus subsequent NFC pairing for existing shoes.
- **Theme (`Theme.kt`, `Color.kt`):**
  - Supports dark, light, and system-default themes via `ShoeTrackerTheme(darkTheme: Boolean)`.
  - Light color scheme added alongside existing dark scheme.

### Guidelines
- No deprecated APIs (upgraded NFC parcelable extraction, modern Drive API client, suppressed unsupported compileSdk warnings).
- Modular code.
- Files kept under 350 lines.
- Always check and update memory.

