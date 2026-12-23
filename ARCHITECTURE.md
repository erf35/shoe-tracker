# Code Architecture & File Map

This document describes the high-level architecture, module breakdown, data flows, and file organization for the **NFC Shoe Mileage Tracker** Android application.

> [!IMPORTANT]
> **Maintenance Note:** Whenever adding, moving, or modifying components, update both `ARCHITECTURE.md` and `MEMORY.md`.

---

## 1. Architectural Overview

```mermaid
graph TD
    UI["Compose UI\nSyncScreen, AddShoeScreen, SettingsScreen"] -->|Observes StateFlow| VM[ShoeViewModel]
    WIDGET["Glance Widget\nShoeWidget, ToggleShoeAction"] -->|Delegates toggle| STC[StepTrackingCoordinator]
    MAIN[MainActivity] -->|NFC, Permissions, EdgeToEdge, Installer| VM

    VM -->|Hybrid Tracking| STC
    VM -->|App Updates| GUM[GitHubUpdateManager]
    VM -->|Settings| SM[SettingsManager]
    VM -->|Local Ledger| LDM[LocalDataManager]
    VM -->|Cloud Sync| DM[DriveManager]
    DM -->|OAuth| AM[AuthManager]

    STC -->|Primary| HCM[HealthConnectManager]
    STC -->|Fallback| SSM[StepSensorManager]
    STC -->|Persists| LDM
    STC -->|Updates| TNM[TrackingNotificationManager]
    STC -->|Refreshes| WIDGET

    LDM --> PREF[("SharedPreferences\nLocal JSON")]
    SM --> PREF_SETT[("SharedPreferences\nSettings")]
    SSM --> PREF_SENS[("SharedPreferences\nStep Baseline")]
    DM --> GDRIVE[("Google Drive AppData\nshoes_ledger.json")]
    GUM --> GH[("GitHub Releases API\n& APK FileProvider")]
    HCM --> HC[("Android Health Connect")]
    SSM --> SENS[("Hardware Step Counter")]
```

---

## 2. Directory Structure & File Map

```
bold-turing/
├── .github/workflows/
│   └── release.yml                      # CI workflow: tests, signs release APK, publishes GitHub Release
├── .gitignore                           # Excludes build/cache/local IDE files (keeps debug.keystore)
├── AGENTS.md                            # Agent workflow rules & build commands
├── ARCHITECTURE.md                      # System architecture & file map (this file)
├── MEMORY.md                            # High-level project state & conventions
├── build.gradle.kts                     # Root Gradle configuration
├── settings.gradle.kts                  # Gradle settings
├── gradle.properties                    # JVM & local JDK settings
├── keystores/debug.keystore             # Tracked keystore for consistent SHA-1 & fallback signing
└── app/
    ├── build.gradle.kts                 # BuildConfig, CI versioning, conditional release signing
    └── src/main/
        ├── AndroidManifest.xml          # NFC, Health Connect, Activity Recognition, FileProvider
        ├── res/
        │   ├── drawable/ic_notification_shoe.xml
        │   └── xml/file_paths.xml       # FileProvider path for cached update APKs
        └── java/com/example/shoetracker/
            ├── MainActivity.kt          # Entry point, edge-to-edge, permissions, NFC & APK installer
            ├── data/
            │   ├── auth/AuthManager.kt
            │   ├── drive/DriveManager.kt
            │   ├── health/
            │   │   ├── HealthConnectManager.kt    # Partial-grant HC reads, workouts, height & intent
            │   │   ├── StepSensorManager.kt       # Hardware TYPE_STEP_COUNTER & baseline storage
            │   │   ├── StepTrackingCoordinator.kt # Unified toggle/live-stats/diagnostics engine
            │   │   └── StrideEstimator.kt         # 4-tier auto walk/run stride calibration
            │   ├── importer/
            │   │   ├── RouteFileParser.kt         # GPX/TCX/KML XML parser, Haversine & SHA-256
            │   │   └── ImportHistoryManager.kt    # Duplicate tracking & undo history
            │   ├── local/
            │   │   ├── CsvExporter.kt             # Shoes CSV export including Category
            │   │   ├── LocalDataManager.kt
            │   │   └── SettingsManager.kt         # Units, theme, source, stride, categories, sort
            │   ├── model/ShoeRecord.kt            # ShoeRecord (+ category) & ShoeSorter
            │   ├── nfc/NfcManager.kt
            │   ├── notification/TrackingNotificationManager.kt
            │   ├── sessions/SessionHistoryManager.kt # Persisted tracking session log & summaries
            │   └── update/
            │       ├── FeedbackHelper.kt          # Bug/feedback markdown, diagnostics & GH URL
            │       └── GitHubUpdateManager.kt     # GitHub Releases check, APK download & install
            ├── ui/
            │   ├── AppNavigation.kt               # NavHost for all 5 app screens
            │   ├── ShoeViewModel.kt               # StateFlows, offline-first auth, sync, updates
            │   ├── ImportViewModel.kt             # Route parsing, HC workout browser, batch state
            │   ├── SessionsViewModel.kt           # Session history filters & refresh
            │   ├── components/
            │   │   ├── ActiveShoeHeroCard.kt      # Pulsing live tracking hero card
            │   │   ├── CollectionFilterBar.kt     # Category filter chips & sort dropdown
            │   │   ├── ImportDialogs.kt           # Editable import preview & batch confirm dialogs
            │   │   ├── SettingsDialogs.kt         # Bug/Feedback & Manage Categories dialogs
            │   │   ├── ShoeCard.kt                # Reorderable M3 card with category & progress ring
            │   │   ├── ShoeDialogs.kt             # Edit, Delete, NFC Confirm, Update dialogs
            │   │   └── StrideCalibrationDialog.kt # Flat-route, Maps file, live sensor & height cal
            │   ├── screens/
            │   │   ├── SyncScreen.kt
            │   │   ├── SessionsScreen.kt          # Session log, summary hero & filters
            │   │   ├── ImportActivityScreen.kt    # Route picker, HC workouts & Recent Imports
            │   │   ├── AddShoeScreen.kt
            │   │   ├── SettingsScreen.kt          # Categorized options, support & updates
            │   │   └── SettingsComponents.kt      # Cards, rows, diagnostic pills, segmented control
            │   └── theme/
            │       ├── Color.kt                   # Athletic cobalt + emerald palette
            │       └── Theme.kt                   # Dark/Light + optional Material You dynamic color
            └── widget/
                ├── ShoeWidget.kt                  # Day/night Glance widget with LIVE badge
                ├── ShoeWidgetReceiver.kt
                └── ToggleShoeAction.kt            # Delegates to StepTrackingCoordinator
    └── src/test/java/com/example/shoetracker/
        ├── data/health/StepTrackingCoordinatorTest.kt
        ├── data/health/StrideEstimatorTest.kt
        ├── data/importer/ImportHistoryManagerTest.kt
        ├── data/importer/RouteFileParserTest.kt
        ├── data/local/FakeSharedPreferences.kt
        ├── data/local/LocalDataManagerTest.kt
        ├── data/local/SettingsManagerTest.kt
        ├── data/model/ShoeRecordTest.kt
        ├── data/sessions/SessionHistoryManagerTest.kt
        ├── data/update/FeedbackHelperTest.kt
        └── data/update/GitHubUpdateManagerTest.kt
```

---

## 3. Key Data Flows

### A. Hybrid Tracking (Start / Stop / Live Poll)
1. Triggered from UI (`SyncScreen`), Home Widget (`ToggleShoeAction`), or NFC scan (`MainActivity` -> `NfcScanConfirmDialog` or instant toggle).
2. `StepTrackingCoordinator.toggleShoe()` reads local ledger, auto-stops any active shoe, starts/stops target shoe, records or clears `StepSensorManager` baseline, saves to `LocalDataManager`, updates `TrackingNotificationManager`, and refreshes `ShoeWidget`.
3. `ShoeViewModel.startLiveUpdates()` polls every 5s only while resumed and a shoe is active, updating `ActiveShoeHeroCard`, `ShoeCard`, and the ongoing notification.

### B. GitHub Releases Self-Update
1. Pushing a `v*` tag triggers `.github/workflows/release.yml`, running unit tests, building a signed `ShoeTracker-vX.Y.Z.apk`, and publishing a GitHub Release.
2. On launch (silently) or via Settings ("Check"), `GitHubUpdateManager` queries `/releases/latest`, compares semver, downloads the `.apk` with progress to `cacheDir/updates/`, and launches the Android package installer via `FileProvider`.
