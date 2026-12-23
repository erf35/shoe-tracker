# Project Memory

## Project: NFC Shoe Mileage Tracker
An Android app (Kotlin, API 34, Jetpack Compose, Jetpack Glance) to track mileage and steps of shoes using NFC tags, Health Connect, hardware step sensor fallback, Google Drive (App Data folder), and in-app GitHub Releases updates.

### Architecture & Components
- **NFC (`NfcManager.kt`):**
  - Foreground Dispatch with NDEF (`text/plain`), Tag, and Tech discovery filters; writes/decodes UUID NDEF text records with `0x3F` mask and safe `finally` closing.
  - `android.hardware.nfc` marked `required="false"` in Manifest so the app installs/runs on all devices.
  - Scanning a paired tag shows a Material 3 Compose `NfcScanConfirmDialog` by default, or toggles immediately when **Instant NFC Toggle** is enabled in Settings.
- **Hybrid Step & Distance Tracking (`HealthConnectManager.kt`, `StepSensorManager.kt`, `StepTrackingCoordinator.kt`, `StrideEstimator.kt`):**
  - **Root cause fixed:** Added `android.permission.health.READ_DISTANCE`, `READ_HEALTH_DATA_IN_BACKGROUND`, `READ_HEIGHT`, `ACTIVITY_RECOGNITION`, and `<queries>` for `com.google.android.apps.healthdata` to `AndroidManifest.xml`.
  - `StrideEstimator`: 4-tier automatic walking/running stride calibration (Health Connect measured workouts -> Health Connect 30d totals -> Health Connect `HeightRecord` -> local shoe ledger), plus flat-route calibration (`StrideCalibrationDialog.kt`: known distance in `m`/`km`/`mi`, Maps KML/GPX/TCX import including `<gx:coord>`, optional live hardware step counter test, and height estimator).
  - `HealthConnectManager`: handles partial permission grants (returns steps even if distance permission isn't granted), exposes SDK availability/update status, and opens Health Connect settings/Play Store.
  - `StepSensorManager`: hardware `Sensor.TYPE_STEP_COUNTER` one-shot reader with persistent per-shoe baseline and reboot-reset handling.
  - `StepTrackingCoordinator`: single shared engine used by both `ShoeViewModel` and `ToggleShoeAction` (widget). Supports `Auto` (Health Connect primary + phone sensor fallback), `Health Connect`, and `Phone Sensor` modes with configurable stride length for distance estimation.
- **GitHub Releases Auto-Updater (`GitHubUpdateManager.kt`, `.github/workflows/release.yml`):**
  - Default public repository configured as `erf35/shoe-tracker` (via `BuildConfig.GITHUB_REPO`, editable in Settings).
  - Checks public GitHub Releases API (`/releases/latest`) for a newer semver tag containing an `.apk` asset, configured via `BuildConfig.GITHUB_REPO` or editable in Settings.
  - Downloads APK to `cacheDir/updates/` with progress updates and launches system package installer via `FileProvider` (checking `canRequestPackageInstalls()` first).
  - GitHub Actions workflow triggered on `v*` tags (and manual dispatch) runs tests, builds signed release APK (GitHub Secrets keystore when present, fallback to `keystores/debug.keystore` so in-place upgrades and Google Sign-In SHA-1 stay intact), and publishes the GitHub Release.
- **Notifications (`TrackingNotificationManager.kt`):**
  - Uses monochrome vector icon `R.drawable.ic_notification_shoe`, channel `active_shoe_channel` (`IMPORTANCE_LOW`), `setOnlyAlertOnce(true)`, and displays live session steps when available.
- **Storage, Auth & Sync (`LocalDataManager.kt`, `DriveManager.kt`, `AuthManager.kt`):**
  - Offline-first local JSON `SharedPreferences` ledger with dirty-flag tracking (`hasUnsyncedChanges`).
  - Silent Google Sign-In on launch never forces an auth modal; users can opt into Drive sync from Settings.
  - Respects `autoSync` toggle before pushing mutations to Drive; supports manual sync, CSV export, and full data wipe.
- **Settings (`SettingsManager.kt`):**
  - Reactive `StateFlow` settings: `distanceUnit` (km/mi), `darkMode` (system/light/dark), `useDynamicColor`, `autoSync`, `showActiveShoeNotification`, `defaultStepGoal`, `enableStepTracking`, `trackingSource` (auto/health_connect/phone_sensor), `strideLengthMeters`, `instantNfcToggle`, `githubRepo`.
  - Distance stored in km internally; converted via `convertDistance()` and `convertToKm()` (fixing the Edit Shoe km/mi mismatch).
- **UI Layer (Material 3 Athletic Theme):**
  - Palette: cobalt primary + emerald active accents + amber/coral lifespan indicators, optional Material You Dynamic Color on Android 12+, `enableEdgeToEdge()`.
  - Modular components: `ActiveShoeHeroCard`, `ShoeCard`, `ShoeDialogs` (`EditShoeDialog`, `DeleteShoeDialog`, `NfcScanConfirmDialog`, `UpdateAvailableDialog`), `SettingsComponents`.
  - Screens: `SyncScreen` (TopAppBar, update/permission/NFC banners, live hero card, reorderable shoe list, FAB), `AddShoeScreen` (properly clears `pendingShoeName` on cancel), `SettingsScreen` (Updates, Step Tracking & Diagnostics, NFC, Appearance, Account & Sync, Data).
- **Home Screen Widget (`ShoeWidget.kt`, `ToggleShoeAction.kt`):**
  - Day/night Glance `ColorProvider`, rounded corners, `LIVE` badge, respects `distanceUnit` and `enableStepTracking`.
  - `ToggleShoeAction` delegates directly to `StepTrackingCoordinator` so widget toggles share sensor fallback, notifications, and error handling.
- **Walk/Run Activity & Route Importer (`RouteFileParser.kt`, `ImportHistoryManager.kt`, `ImportViewModel.kt`, `ImportActivityScreen.kt`, `ImportDialogs.kt`):**
  - Imports **GPX / TCX / KML** route files via SAF picker AND Android `ACTION_VIEW` / `ACTION_SEND` intents (multi-segment GPX Haversine distance, `<rtept>` fallback, TCX `<DistanceMeters>` with coordinate fallback, KML `lon,lat` order).
  - Imports past **Health Connect workouts** (`ExerciseSessionRecord` using `READ_EXERCISE` + aggregated `StepsRecord`/`DistanceRecord`) with `30d`/`90d` and `Walk & Run`/`All` filters plus **"Select multiple"** batch mode.
  - Editable preview dialog with target shoe selector, Walk/Run/Saved stride preset chips, duplicate warnings (SHA-256 content hash for files, `hc:<sessionId>` for workouts), and Recent Imports list with one-tap **Undo**.
- **Shoe Categories, Sorting & Session History (`ShoeRecord.kt`, `ShoeSorter`, `SessionHistoryManager.kt`, `SessionsViewModel.kt`, `SessionsScreen.kt`, `CollectionFilterBar.kt`, `CsvExporter.kt`):**
  - `ShoeRecord.category: String? = null` (legacy JSON defaults safely to `"General"` via `effectiveCategory()`), customizable in `AddShoeScreen`, `EditShoeDialog`, and managed in **Settings → Shoes → Manage Categories**; included in CSV export (`CsvExporter.kt`).
  - `SyncScreen` adds category filter chips and persistent sort order (`Manual`, `Name A–Z`, `Most Steps`, `Most Distance`, `Most Worn %`, `Recently Used`). Drag-to-reorder stays enabled only in `Manual` + unfiltered view.
  - `SessionHistoryManager` logs every stopped tracking session (App/NFC/Widget) and imported walk/run activity; `SessionsScreen` shows summary stats, shoe/category filters, and delete (with optional subtract from shoe totals).
- **Categorized Settings, Bug Report & Feedback (`SettingsScreen.kt`, `SettingsDialogs.kt`, `FeedbackHelper.kt`):**
  - Options grouped under a filterable category bar (`All`, `Tracking`, `Shoes`, `Appearance`, `Sync & Data`, `Support`).
  - **Report a Bug** and **Send Feedback** dialogs include privacy-safe app/tracking diagnostics (no emails/PII), **Open on GitHub** pre-filled issues (`bug`/`enhancement`), and **Copy Report**.
- **Unit Testing Suite (`src/test/java/`):**
  - `ShoeRecordTest.kt`, `LocalDataManagerTest.kt`, `SettingsManagerTest.kt`, `StepTrackingCoordinatorTest.kt`, `StrideEstimatorTest.kt`, `GitHubUpdateManagerTest.kt`, `FeedbackHelperTest.kt`, `RouteFileParserTest.kt`, `ImportHistoryManagerTest.kt`, `SessionHistoryManagerTest.kt`.

### Build & Tooling
- **AGP:** `8.13.2`, **Kotlin:** `1.9.0`, **Compile/Target SDK:** `34`, **Min SDK:** `26`.
- **CI Properties:** `-PversionName`, `-PversionCode`, `-PgithubRepo` wired into `BuildConfig` and `defaultConfig`.
- **Signing:** `release` uses env/property keystore if configured, else falls back to `keystores/debug.keystore`.
- **`.gitignore`:** Ignores build/cache/local IDE files while keeping `keystores/debug.keystore` tracked.
