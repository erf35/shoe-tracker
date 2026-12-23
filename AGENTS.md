# Agent Workflow & Project Rules for NFC Shoe Mileage Tracker

Welcome AI Agent / Developer! This file defines the mandatory workflow rules, architectural standards, and verification guidelines for working on this codebase.

---

## 1. Core Workflow Rules

1. **Check Documentation First**:
   - Always read [`MEMORY.md`](file:///C:/Users/efrem/Documents/antigravity/bold-turing/MEMORY.md) and [`ARCHITECTURE.md`](file:///C:/Users/efrem/Documents/antigravity/bold-turing/ARCHITECTURE.md) before writing or modifying code.
2. **Keep Documentation Up-To-Date**:
   - After modifying components, adding parameters, or changing dependencies, **immediately update [`MEMORY.md`](file:///C:/Users/efrem/Documents/antigravity/bold-turing/MEMORY.md) and [`ARCHITECTURE.md`](file:///C:/Users/efrem/Documents/antigravity/bold-turing/ARCHITECTURE.md)**.
3. **Modularity & File Limits**:
   - Keep files modular and decoupled.
   - Recommended maximum length: **350 lines** (strict upper bound of 500 lines). If a file approaches this limit, refactor components into sub-packages or helper modules.
4. **Zero Symptom Patches**:
   - Never suppress errors, wrap broken calls in empty `try/catch` blocks, or disable failing tests. Always fix the underlying root cause.

---

## 2. Architecture & Data Principles

- **Single Active Shoe Enforcement**: Starting any shoe tracking automatically stops and calculates step counts for any currently active shoe to prevent double-counting.
- **State Hoisting**: Keep Compose UI components (`ui/screens/`) stateless where possible, relying on `ShoeViewModel` state flows.
- **Home Widget Sync**: Any mutation to active shoe status or step counts **must** trigger `ShoeWidget().updateAll(context)` and update `TrackingNotificationManager`.
- **Offline First**: Primary data store is local JSON `SharedPreferences` in `LocalDataManager`. Cloud sync via `DriveManager` works asynchronously in the background.

---

## 3. Verification & Build Commands

- **Assemble Debug APK**:
  ```cmd
  .\gradlew.bat assembleDebug
  ```
- **Run Unit Tests**:
  ```cmd
  .\gradlew.bat test
  ```
- **Check Lint / Formatting**:
  ```cmd
  .\gradlew.bat lint
  ```
